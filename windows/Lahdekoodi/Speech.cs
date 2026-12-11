using System;
using System.Collections.Concurrent;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;
using System.Threading.Tasks;
using NAudio.Wave;

namespace Kameraprompti {
internal sealed class Recognizer {
    [DllImport("Puhe",CallingConvention=CallingConvention.Cdecl)] static extern IntPtr tp_open(byte[] model, UIntPtr size);
    [DllImport("Puhe",CallingConvention=CallingConvention.Cdecl)] static extern int tp_decode(IntPtr ctx,float[] pcm,int length,int threads);
    [DllImport("whisper",CallingConvention=CallingConvention.Cdecl)] static extern int whisper_full_n_segments(IntPtr ctx);
    [DllImport("whisper",CallingConvention=CallingConvention.Cdecl)] static extern IntPtr whisper_full_get_segment_text(IntPtr ctx,int index);
    [DllImport("whisper",CallingConvention=CallingConvention.Cdecl)] static extern void whisper_free(IntPtr ctx);
    IntPtr context;
    readonly object gate=new object();
    public void Load() {
        lock(gate){
            if(context!=IntPtr.Zero)return;
            byte[] bytes=File.ReadAllBytes(Path.Combine(AppDomain.CurrentDomain.BaseDirectory,"ggml-small-q5_1.bin"));
            context=tp_open(bytes,(UIntPtr)(uint)bytes.Length);
            if(context==IntPtr.Zero)throw new InvalidOperationException("Puhemallin avaaminen epäonnistui. Pura ZIP uudelleen.");
        }
    }
    public void Release(){lock(gate){if(context!=IntPtr.Zero){whisper_free(context);context=IntPtr.Zero;}}}
    public string Decode(float[] samples,Func<bool> cancelled) {
        lock(gate) {
            if(cancelled() || context==IntPtr.Zero)return "";
            int threads=Math.Max(1,Math.Min(4,Environment.ProcessorCount-1));
            if(tp_decode(context,samples,samples.Length,threads)!=0) throw new InvalidOperationException("Puheentunnistus keskeytyi.");
            var result=new StringBuilder();
            for(int i=0; i<whisper_full_n_segments(context); i++) {
                IntPtr ptr=whisper_full_get_segment_text(context,i);
                if(ptr==IntPtr.Zero)continue;
                int len=0;while(Marshal.ReadByte(ptr,len)!=0)len++;
                byte[] bytes=new byte[len];Marshal.Copy(ptr,bytes,0,len);
                result.Append(Encoding.UTF8.GetString(bytes));
            }
            return result.ToString().Trim();
        }
    }
}

internal sealed class Chunker {
    const int rate=16000;
    readonly List<float> audio=new List<float>(rate*6);
    readonly Queue<float> lead=new Queue<float>();
    int quiet,voiced;
    bool active;
    double noise=0.001;
    public void Add(float[] frame, Action<float[]> submit, VoiceTrace trace=null) {
        if(frame.Length==0)return;
        double energy=0;foreach(var v in frame)energy+=v*v;
        double rms=Math.Sqrt(energy/frame.Length);
        bool voice=rms>Math.Max(0.0018,Math.Min(0.018,noise*2.8));
        if(trace!=null)trace.Push(voice?rms:0,frame.Length*1000.0/rate);
        if(!active && !voice)noise=noise*0.95+rms*0.05;
        if(!active){
            if(!voice){
                foreach(var v in frame)lead.Enqueue(v);
                while(lead.Count>rate/4)lead.Dequeue();
                return;
            }
            active=true;audio.AddRange(lead);lead.Clear();
        }
        audio.AddRange(frame);
        if(voice){quiet=0;voiced+=frame.Length;}else quiet+=frame.Length;
        // Prefer a short word boundary in continuous speech, then fall back to an overlapping cut.
        bool boundary=audio.Count>=rate*1.8 && voiced>=rate*1.1 && quiet>=rate*0.10;
        bool split=!boundary && audio.Count>=rate*2.8 && quiet<rate/4;
        if(quiet<rate*0.28 && !boundary && !split)return;
        if(voiced>=rate*0.16){
            var samples=audio.ToArray();
            if(samples.Length<rate*1.1)Array.Resize(ref samples,(int)(rate*1.1));
            submit(samples);
        }
        var tail=split?audio.Skip(Math.Max(0,audio.Count-rate/2)).ToArray():null;
        active=split;audio.Clear();quiet=0;voiced=0;
        if(tail!=null)audio.AddRange(tail);
    }
}

internal sealed class Listener {
    public readonly VoiceTrace Trace=new VoiceTrace();
    readonly Recognizer model;
    readonly Action<string,int> heard;
    readonly Action<string> error;
    internal int Epoch {get{return Volatile.Read(ref epoch);}}
    int epoch;
    sealed class Clip {public float[] Samples;public int Epoch;}
    readonly BlockingCollection<Clip> clips=new BlockingCollection<Clip>(3);
    readonly object sync=new object();
    Chunker chunker=new Chunker();
    WaveInEvent input;
    volatile bool stopped;
    public Listener(Recognizer m,Action<string,int> h,Action<string> e){model=m;heard=h;error=e;}
    public void Start(int device) {
        input=new WaveInEvent{DeviceNumber=device,BufferMilliseconds=50,NumberOfBuffers=4,WaveFormat=new WaveFormat(16000,16,1)};
        input.DataAvailable+=Receive;
        input.RecordingStopped+=(s,e)=>{
            input.Dispose();
            if(!stopped){Stop(false);error(e.Exception==null?"Mikrofoni sulkeutui. Valitse mikrofoni uudelleen.":e.Exception.Message);}
        };
        try{input.StartRecording();}
        catch{stopped=true; input.Dispose();throw;}
        Task.Run((Action)Work);
    }
    void Receive(object sender,WaveInEventArgs e) {
        lock(sync){
            if(stopped)return;
            var frame=new float[e.BytesRecorded/2];
            for(int i=0;i<frame.Length;i++)frame[i]=(short)(e.Buffer[2*i]|(e.Buffer[2*i+1]<<8))/32768f;
            chunker.Add(frame,pcm=>{
                var clip=new Clip{Samples=pcm,Epoch=Epoch};
                if(!clips.TryAdd(clip)){Clip old;clips.TryTake(out old);clips.TryAdd(clip);}
            },Trace);
        }
    }
    void Work(){
        try{
            foreach(var clip in clips.GetConsumingEnumerable()){
                if(stopped)break;
                string result=model.Decode(clip.Samples,()=>stopped || clip.Epoch!=Epoch);
                if(!stopped && result.Length>0 && clip.Epoch==Epoch)heard(result,clip.Epoch);
            }
        }catch(Exception e){if(!stopped)error(e.Message);}
    }
    public void ResetPosition(){
        lock(sync){Interlocked.Increment(ref epoch); chunker=new Chunker();Clip clip;while(clips.TryTake(out clip)){} }
    }
    public void Stop(bool releaseMic=true){
        lock(sync){if(stopped)return;stopped=true;clips.CompleteAdding();}
        if(releaseMic && input!=null)input.StopRecording();
    }
}
}
