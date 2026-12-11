using System;
using System.Collections.Generic;
using System.Linq;
using System.Text.RegularExpressions;

namespace Kameraprompti {
internal sealed class Tracker {
    sealed class Word { public string Key; public int Line; }
    struct Hit {
        public double Score;
        public int Count, First, Last, LineCount;
        public string FirstKey, LineKey;
        public bool Distinct, LineDistinct;
    }
    struct Candidate {
        public double Score, Rank;
        public int End;
    }
    readonly List<Word> words = new List<Word>();
    readonly int[] start;
    readonly HashSet<string> vocabulary=new HashSet<string>();
    readonly Dictionary<string,string[]> joinedScriptWords=new Dictionary<string,string[]>();
    public readonly string[] Lines;
    public int Line { get; private set; }
    int next;
    string[] pending=new string[0];
    DateTime lastInput;
    static readonly Regex tokens = new Regex(@"[\p{L}\p{Nd}]+", RegexOptions.Compiled);
    static readonly HashSet<string> filler = new HashSet<string>(
        "ja se sen senkin siis sit sitten tota tuota niin nyt tän ton mun sun mä mää minä sä sinä me tää tämä toi tuo no on tässä tästä sinne tuossa ku kun".Split(' '));
    static readonly Dictionary<string,string> aliases = new Dictionary<string,string> {
        {"avaan","avaa"},{"avataan","avaa"},{"avaamme","avaa"},{"auki","avaa"},
        {"lähetystarra","lähetysetiketti"},{"lähetystarran","lähetysetiketti"},{"lähetysetiketin","lähetysetiketti"},
        {"tilauksen","tilaus"},{"tilaukset","tilaus"},{"asiakkaan","asiakas"},
        {"katotaan","katso"},{"katsotaan","katso"},{"katsomme","katso"},
        {"tulostan","tulosta"},{"tulostetaan","tulosta"},{"tulostamme","tulosta"}
    };
    static string[] Keys(string s) {
        var all = tokens.Matches(s.ToLowerInvariant()).Cast<Match>().Select(m => m.Value)
            .Where(v => !filler.Contains(v)).Select(v => aliases.ContainsKey(v) ? aliases[v] : v).ToArray();
        return all;
    }
    public Tracker(string[] lines) {
        Lines = lines; start = new int[lines.Length+1];
        for(int i=0;i<lines.Length;i++){
            start[i]=words.Count;
            foreach(var key in Keys(lines[i])) words.Add(new Word{Key=key,Line=i});
        }
        start[lines.Length]=words.Count;
        foreach(var w in words)vocabulary.Add(w.Key);
        for(int i=1;i<words.Count;i++) {
            string first=words[i-1].Key, second=words[i].Key;
            string combined=first+second;
            if(combined.Length>=6 && !vocabulary.Contains(combined))
                joinedScriptWords[combined]=new[]{first,second};
        }
    }
    public Tracker Copy() { return (Tracker)MemberwiseClone(); }
    public void Go(int line) {
        Line=Math.Max(0,Math.Min(line,Lines.Length)); next=start[Line];pending=new string[0];
    }
    static double Similarity(string a,string b) {
        if(a==b) return 1;
        int n=Math.Min(a.Length,b.Length), longest=Math.Max(a.Length,b.Length);
        if(n<4 || a[0]!=b[0]) return 0;
        int prefix=1;
        while(prefix<n && a[prefix]==b[prefix]) prefix++;
        if(prefix>=4 && prefix>=0.60*longest && longest-n<=5) return 0.83;
        // A single internal typo or a doubled/missing letter.
        if(n>=5 && longest-n<=1) {
            int i=prefix,j=prefix;
            if(a.Length>=b.Length)i++;
            if(b.Length>=a.Length)j++;
            while(i<a.Length && j<b.Length && a[i]==b[j]){i++; j++;}
            if(i==a.Length && j==b.Length) return 0.87;
        }
        return 0;
    }
    static bool SimilarEnding(string heard,string expected) {
        if(expected.Length<5 || expected.Length!=heard.Length)return false;
        int mismatches=0;
        for(int i=0;i<heard.Length;i++)
            if(heard[i]!=expected[i] && ++mismatches>2)return false;
        return mismatches<=2 && heard[heard.Length-1]==expected[expected.Length-1];
    }
    static Hit Penalize(Hit h,double n){h.Score=Math.Max(0,h.Score-n);return h;}
    static IEnumerable<string> LiteralWords(string text) {
        return tokens.Matches(text).Cast<Match>().Select(match => match.Value);
    }
    public void Hear(string transcript) {
        var parts=Keys(transcript);
        var joined=new List<string>();
        for(int i=0;i<parts.Length;i++){
            if(i+1<parts.Length && vocabulary.Contains(parts[i]+parts[i+1]))joined.Add(parts[i]+parts[++i]);
            else {
                string[] pair;
                if(joinedScriptWords.TryGetValue(parts[i],out pair))joined.AddRange(pair);
                else joined.Add(parts[i]);
            }
        }
        if (Line == Lines.Length) return;
        if (start[Line] == start[Line+1] && string.Equals(
            string.Join(" ", LiteralWords(transcript)), string.Join(" ", LiteralWords(Lines[Line])),
            StringComparison.OrdinalIgnoreCase) && tokens.IsMatch(transcript)) {
            Go(Line+1);
            return;
        }
        if(joined.Count==0)return;
        var now=DateTime.UtcNow;
        var prefix=(now-lastInput).TotalSeconds<5?pending:new string[0];
        lastInput=now;
        var heard=prefix.Concat(joined).ToArray();
        pending=heard.Skip(Math.Max(0,heard.Length-5)).ToArray();
        int lo=Math.Max(0,next-16), n=words.Count-lo;
        var prev=new Hit[n+1]; var row=new Hit[n+1];
        var candidates=new Candidate[Lines.Length];
        for(int k=0;k<heard.Length;k++) {
            string key=heard[k];
            row[0]=new Hit();
            for(int j=1;j<=n;j++) {
                int index=lo+j-1;
                var word=words[index];
                var left=Penalize(row[j-1],0.31);
                var up=Penalize(prev[j],0.24);
                var cell=left.Score>up.Score?left:up;
                double sim=Similarity(key,word.Key);
                var previous=prev[j-1];
                // A noisy last word is usable when its two preceding anchors already place it.
                if(sim==0 && word.Line==Line && index==start[Line+1]-1 && previous.Score>=3.5 &&
                    previous.LineDistinct && previous.Last==index-1 && SimilarEnding(key,word.Key))sim=0.6;
                if(sim>0){
                    var h=prev[j-1];
                    if(h.Score<=0) h=new Hit{First=index,FirstKey=word.Key};
                    if(h.Count==0 || words[h.Last].Line!=word.Line) {
                        h.LineCount=0;
                        h.LineDistinct=false;
                        h.LineKey=word.Key;
                    }
                    h.LineCount++;
                    h.LineDistinct |= h.LineKey!=word.Key;
                    h.Distinct |= h.FirstKey!=word.Key;
                    h.Score+=sim==1?2.0:(sim<0.7?0.9:1.55);
                    h.Count++;
                    h.Last=index;
                    if(h.Score>=cell.Score)cell=h;
                    if(k>=prefix.Length) {
                        bool current=word.Line==Line;
                        bool adjacent=word.Line==Line+1;
                        bool single=start[word.Line+1]-start[word.Line]==1;
                        bool exact=sim==1;
                        bool continuing=current && next>start[Line] && index==next && exact;
                        bool supported=h.Distinct && h.Count>=2 && h.Score>=3.05;
                        bool onTarget=h.LineDistinct || (single && exact && h.Count>1 && adjacent);
                        bool fullCue=h.LineCount>=2 && h.First==start[word.Line] && index+1==start[word.Line+1];
                        bool far=word.Line>Line+3;
                        bool accept=(current && single && exact) || continuing ||
                            (supported && (word.Line<=Line || onTarget) && (!far || h.LineCount>=3 || fullCue));
                        // On a long line, the first and last words alone can coincide by chance.
                        bool guessedEnding=index==start[word.Line+1]-1 && h.LineCount<=2 &&
                            index-Math.Max(current?next:h.First,h.First)>=6;
                        if(accept && !guessedEnding) {
                            double rank=h.Score-0.14*Math.Min(12,Math.Abs(word.Line-Line));
                            if(rank>candidates[word.Line].Rank)
                                candidates[word.Line]=new Candidate{Score=h.Score,Rank=rank,End=index};
                        }
                    }
                }
                row[j]=cell;
            }
            var temp=prev; prev=row; row=temp;
        }
        Candidate best=new Candidate();
        foreach (var c in candidates) if(c.Rank>best.Rank)best=c;
        if(best.Score<=0 || best.End<next)return;
        int end=best.End, target=words[end].Line;
        if(target>Line) {
            // Repeated openings give no reliable location. Wait for a distinguishing word.
            for(int i=Math.Max(0,Line-1);i<Lines.Length;i++) {
                if(i!=target && candidates[i].Score>=best.Score-0.40)return;
            }
        }
        next=end+1; Line=words[end].Line;
        if(next>=start[Line+1]){Line++;pending=new string[0];}
    }
}

internal static class Script {
    public static string[] Split(string text,Func<string,bool> fits) {
        var result=new List<string>();
        foreach(string sentence in Regex.Split(text.Trim(),@"(?:\r\n|\r|\n)+|(?<=[.!?…])\s+")) {
            string line="";
            foreach(string word in Regex.Split(sentence.Trim(),@"\s+")) {
                if(word.Length==0) continue;
                string joined=line.Length==0?word:line+" "+word;
                if(line.Length>0 && !fits(joined)){result.Add(line);line=word;}
                else line=joined;
            }
            if(line.Length>0)result.Add(line);
        }
        return result.ToArray();
    }
}
}
