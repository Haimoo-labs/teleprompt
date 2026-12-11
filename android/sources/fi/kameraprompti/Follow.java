package fi.kameraprompti;

import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* loaded from: classes.dex */
final class Follow {
    static final Pattern TOKEN = Pattern.compile("[\\p{L}\\p{N}]+");
    long evidenceAt = -10000;
    int evidenceLine = -1;
    boolean finished;
    int line;
    final String[] lines;
    final String[][] words;

    /* JADX WARN: Can't fix incorrect switch cases order, some code will duplicate */
    /* JADX WARN: Code restructure failed: missing block: B:21:0x0033, code lost:
    
        if (r2.equals("katso") == false) goto L52;
     */
    /* JADX WARN: Code restructure failed: missing block: B:29:0x0048, code lost:
    
        if (r2.equals("kato") == false) goto L52;
     */
    /* JADX WARN: Code restructure failed: missing block: B:31:0x004b, code lost:
    
        return "katso";
     */
    /* JADX WARN: Failed to restore switch over string. Please report as a decompilation issue
    java.lang.NullPointerException: Cannot invoke "java.util.List.iterator()" because the return value of "jadx.core.dex.visitors.regions.SwitchOverStringVisitor$SwitchData.getNewCases()" is null
    	at jadx.core.dex.visitors.regions.SwitchOverStringVisitor.restoreSwitchOverString(SwitchOverStringVisitor.java:109)
    	at jadx.core.dex.visitors.regions.SwitchOverStringVisitor.visitRegion(SwitchOverStringVisitor.java:66)
    	at jadx.core.dex.visitors.regions.DepthRegionTraversal.traverseIterativeStepInternal(DepthRegionTraversal.java:77)
    	at jadx.core.dex.visitors.regions.DepthRegionTraversal.traverseIterativeStepInternal(DepthRegionTraversal.java:82)
    	at jadx.core.dex.visitors.regions.DepthRegionTraversal.traverseIterative(DepthRegionTraversal.java:31)
    	at jadx.core.dex.visitors.regions.SwitchOverStringVisitor.visit(SwitchOverStringVisitor.java:60)
     */
    /* JADX WARN: Removed duplicated region for block: B:54:0x0084  */
    /* JADX WARN: Removed duplicated region for block: B:78:0x00c9 A[ADDED_TO_REGION, ORIG_RETURN, RETURN] */
    /*
        Code decompiled incorrectly, please refer to instructions dump.
        To view partially-correct add '--show-bad-code' argument
    */
    static java.lang.String norm(java.lang.String r2) {
        /*
            int r0 = r2.hashCode()
            java.lang.String r1 = "katso"
            switch(r0) {
                case -902074753: goto L70;
                case -862512845: goto L64;
                case -427978322: goto L58;
                case 115214: goto L4c;
                case 3284561: goto L42;
                case 3351762: goto L36;
                case 101821626: goto L2f;
                case 103901291: goto L23;
                case 114032711: goto L17;
                case 1121255121: goto Lb;
                default: goto L9;
            }
        L9:
            goto L7c
        Lb:
            java.lang.String r0 = "katsokaa"
            boolean r0 = r2.equals(r0)
            if (r0 != 0) goto L14
            goto L9
        L14:
            java.lang.String r2 = "kattokaa"
            return r2
        L17:
            java.lang.String r0 = "tämän"
            boolean r0 = r2.equals(r0)
            if (r0 != 0) goto L20
            goto L9
        L20:
            java.lang.String r2 = "tän"
            return r2
        L23:
            java.lang.String r0 = "minun"
            boolean r0 = r2.equals(r0)
            if (r0 != 0) goto L2c
            goto L9
        L2c:
            java.lang.String r2 = "mun"
            return r2
        L2f:
            boolean r0 = r2.equals(r1)
            if (r0 != 0) goto L4b
            goto L9
        L36:
            java.lang.String r0 = "minä"
            boolean r0 = r2.equals(r0)
            if (r0 != 0) goto L3f
            goto L9
        L3f:
            java.lang.String r2 = "mä"
            return r2
        L42:
            java.lang.String r0 = "kato"
            boolean r0 = r2.equals(r0)
            if (r0 != 0) goto L4b
            goto L9
        L4b:
            return r1
        L4c:
            java.lang.String r0 = "tuo"
            boolean r0 = r2.equals(r0)
            if (r0 != 0) goto L55
            goto L9
        L55:
            java.lang.String r2 = "toi"
            return r2
        L58:
            java.lang.String r0 = "tarvitse"
            boolean r0 = r2.equals(r0)
            if (r0 != 0) goto L61
            goto L9
        L61:
            java.lang.String r2 = "tarvi"
            return r2
        L64:
            java.lang.String r0 = "tuossa"
            boolean r0 = r2.equals(r0)
            if (r0 != 0) goto L6d
            goto L9
        L6d:
            java.lang.String r2 = "tossa"
            return r2
        L70:
            java.lang.String r0 = "sitten"
            boolean r0 = r2.equals(r0)
            if (r0 != 0) goto L79
            goto L9
        L79:
            java.lang.String r2 = "sit"
            return r2
        L7c:
            java.lang.String r0 = "avaan"
            boolean r0 = r2.equals(r0)
            if (r0 != 0) goto Lc9
            java.lang.String r0 = "avataan"
            boolean r0 = r2.equals(r0)
            if (r0 != 0) goto Lc9
            java.lang.String r0 = "avaamme"
            boolean r0 = r2.equals(r0)
            if (r0 == 0) goto L95
            goto Lc9
        L95:
            java.lang.String r0 = "tilaukse"
            boolean r0 = r2.startsWith(r0)
            if (r0 == 0) goto La0
            java.lang.String r2 = "tilaus"
            return r2
        La0:
            java.lang.String r0 = "lähetystarr"
            boolean r0 = r2.startsWith(r0)
            if (r0 != 0) goto Lc6
            java.lang.String r0 = "lähetysetiket"
            boolean r0 = r2.startsWith(r0)
            if (r0 == 0) goto Lb1
            goto Lc6
        Lb1:
            java.lang.String r0 = "tulostetaan"
            boolean r0 = r2.equals(r0)
            if (r0 != 0) goto Lc3
            java.lang.String r0 = "tulostan"
            boolean r0 = r2.equals(r0)
            if (r0 == 0) goto Lc2
            goto Lc3
        Lc2:
            return r2
        Lc3:
            java.lang.String r2 = "tulosta"
            return r2
        Lc6:
            java.lang.String r2 = "lähetystarra"
            return r2
        Lc9:
            java.lang.String r2 = "avaa"
            return r2
        */
        throw new UnsupportedOperationException("Method not decompiled: fi.kameraprompti.Follow.norm(java.lang.String):java.lang.String");
    }

    static String[] tokens(String str) {
        ArrayList arrayList = new ArrayList();
        Matcher matcher = TOKEN.matcher(str.toLowerCase(Locale.ROOT));
        while (matcher.find()) {
            arrayList.add(norm(matcher.group()));
        }
        return (String[]) arrayList.toArray(new String[0]);
    }

    Follow(String[] strArr) {
        this.lines = strArr;
        this.words = new String[this.lines.length][];
        for (int i = 0; i < this.lines.length; i++) {
            this.words[i] = tokens(this.lines[i]);
        }
    }

    static double similarity(String str, String str2) {
        if (str.equals(str2)) {
            return 1.0d;
        }
        int iMin = Math.min(str.length(), str2.length());
        int iMax = Math.max(str.length(), str2.length());
        if (iMin < 4 || Math.abs(str.length() - str2.length()) > 4) {
            return 0.0d;
        }
        int i = 0;
        while (i < iMin && str.charAt(i) == str2.charAt(i)) {
            i++;
        }
        if (i >= 4 && i >= iMax * 0.64d) {
            return 0.83d;
        }
        if (iMax - iMin <= 1) {
            int i2 = str.length() >= str2.length() ? i + 1 : i;
            if (str2.length() >= str.length()) {
                i++;
            }
            while (i2 < str.length() && i < str2.length() && str.charAt(i2) == str2.charAt(i)) {
                i2++;
                i++;
            }
            if (i2 == str.length() && i == str2.length()) {
                return 0.86d;
            }
        }
        return 0.0d;
    }

    static double match(String[] strArr, String[] strArr2) {
        double dMin;
        double d = 0.0d;
        if (strArr.length == 0) {
            return 0.0d;
        }
        int i = 0;
        double dMax = 0.0d;
        for (int i2 = 0; i2 < strArr2.length; i2++) {
            double dSimilarity = similarity(strArr[strArr.length - 1], strArr2[i2]);
            if (dSimilarity >= 0.8d) {
                int length = strArr.length - 2;
                int i3 = i2;
                int i4 = 1;
                while (length >= 0) {
                    int i5 = i3 - 1;
                    int i6 = -1;
                    double d2 = d;
                    while (i5 >= Math.max(i, i3 - 7)) {
                        double dSimilarity2 = similarity(strArr[length], strArr2[i5]);
                        if (dSimilarity2 > d2) {
                            d2 = dSimilarity2;
                            i6 = i5;
                        }
                        if (i5 > 0) {
                            int i7 = i5 - 1;
                            double dSimilarity3 = similarity(strArr[length], String.valueOf(strArr2[i7]) + strArr2[i5]);
                            if (dSimilarity3 > d2) {
                                d2 = dSimilarity3;
                                i6 = i7;
                            }
                        }
                        if (d2 == 1.0d) {
                            break;
                        }
                        i5--;
                        i = 0;
                    }
                    if (i6 >= 0) {
                        i4++;
                        dSimilarity += d2;
                        i3 = i6;
                    }
                    length--;
                    i = 0;
                    d = 0.0d;
                }
                int i8 = (strArr.length > 4 || i4 < 2 || dSimilarity < 1.85d) ? i : 1;
                if (i8 != 0 || (i4 >= Math.min(2, strArr.length) && i4 >= Math.min(5, strArr.length) * 0.6d)) {
                    if (i8 != 0) {
                        dMin = Math.max(0.67d, dSimilarity / strArr.length);
                    } else {
                        dMin = dSimilarity / Math.min(5, strArr.length);
                    }
                    dMax = Math.max(dMax, dMin);
                }
            }
        }
        return dMax;
    }

    static boolean begins(String[] strArr, String[] strArr2) {
        if (strArr.length < 2 || strArr2.length < 2 || strArr[0].length() + strArr[1].length() < 8) {
            return false;
        }
        for (int iMax = Math.max(0, strArr2.length - 5); iMax < strArr2.length - 1; iMax++) {
            if (similarity(strArr[0], strArr2[iMax]) >= 0.8d) {
                for (int i = iMax + 1; i < Math.min(strArr2.length, iMax + 3); i++) {
                    if (similarity(strArr[1], strArr2[i]) >= 0.8d) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    static boolean nearEnding(String[] strArr, String[] strArr2) {
        if (strArr.length < 4 || strArr2.length < 3) {
            return false;
        }
        int length = strArr.length - 2;
        int i = 0;
        int i2 = 0;
        for (int iMax = Math.max(0, length - 4); iMax <= length; iMax++) {
            int i3 = i;
            while (true) {
                if (i3 < strArr2.length) {
                    if (similarity(strArr[iMax], strArr2[i3]) < 0.8d) {
                        i3++;
                    } else {
                        i2++;
                        i = i3 + 1;
                        if (iMax == length && i2 >= 3) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
    }

    int phraseStrength(String[] strArr, String[] strArr2) {
        int iMax = 0;
        for (int i = 0; i < strArr.length; i++) {
            int iMax2 = Math.max(0, strArr2.length - 7);
            int i2 = -1;
            int i3 = 0;
            int iMin = 0;
            for (int i4 = i; i4 < Math.min(strArr.length, i + 5); i4++) {
                int i5 = iMax2;
                while (i5 < strArr2.length && similarity(strArr[i4], strArr2[i5]) < 0.8d) {
                    i5++;
                }
                if (i5 != strArr2.length) {
                    if (i2 >= 0 && i5 - i2 > 2) {
                        break;
                    }
                    iMax2 = i5 + 1;
                    i3++;
                    iMin += Math.min(8, strArr[i4].length());
                    i2 = i5;
                }
            }
            if (i2 >= strArr2.length - 2 && i3 >= 2 && iMin >= 9) {
                iMax = Math.max(iMax, iMin + (i3 * 4));
            }
        }
        return iMax;
    }

    int locate(String[] strArr) {
        int i = this.line;
        int i2 = 0;
        int iMax = 0;
        for (int iMax2 = Math.max(0, this.line - 1); iMax2 < Math.min(this.words.length, this.line + 6); iMax2++) {
            int iPhraseStrength = phraseStrength(this.words[iMax2], strArr);
            if (iPhraseStrength > i2) {
                i = iMax2;
                iMax = i2;
                i2 = iPhraseStrength;
            } else {
                iMax = Math.max(iMax, iPhraseStrength);
            }
        }
        return (i <= this.line || i2 < iMax + 5) ? this.line : i;
    }

    void move(int i) {
        this.line = Math.max(0, Math.min(this.lines.length - 1, i));
        this.finished = false;
        clear();
    }

    void clear() {
        this.evidenceAt = -10000L;
        this.evidenceLine = -1;
    }

    boolean hear(String str, boolean z, long j) {
        if (this.finished || this.lines.length == 0) {
            return false;
        }
        String[] strArr = tokens(str);
        int i = this.line;
        double dMatch = match(this.words[this.line], strArr);
        int iLocate = locate(strArr);
        double d = 0.66d;
        if (iLocate <= this.line || match(this.words[iLocate], strArr) >= 0.66d) {
            if (dMatch < 0.54d && z && nearEnding(this.words[this.line], strArr)) {
                this.evidenceLine = this.line;
                return commit();
            }
            if (dMatch < 0.54d) {
                int i2 = this.line + 1;
                double dMax = 0.0d;
                while (i2 < Math.min(this.words.length, this.line + 9)) {
                    double dMatch2 = match(this.words[i2], strArr);
                    if (this.words[i2].length >= 2) {
                        if (dMatch2 > dMatch) {
                            dMax = dMatch;
                            i = i2;
                            dMatch = dMatch2;
                        } else {
                            dMax = Math.max(dMax, dMatch2);
                        }
                    }
                    i2++;
                    d = 0.66d;
                }
                if (dMatch - dMax < 0.11d || dMatch < d) {
                    if (this.line + 1 >= this.words.length || !begins(this.words[this.line + 1], strArr) || begins(this.words[this.line], strArr) || (this.line != 0 && begins(this.words[this.line - 1], strArr))) {
                        return false;
                    }
                    move(this.line + 1);
                    return true;
                }
                if (this.line > 0 && match(this.words[this.line - 1], strArr) >= dMatch - 0.08d) {
                    return false;
                }
            }
            if (dMatch < 0.54d) {
                return false;
            }
            boolean z2 = this.evidenceLine == i && j - this.evidenceAt < 1600;
            this.evidenceAt = j;
            this.evidenceLine = i;
            if (z || z2 || (i == this.line && this.words[this.line].length >= 2 && dMatch >= 0.86d)) {
                return commit();
            }
            return false;
        }
        move(iLocate);
        return true;
    }

    boolean quiet(long j) {
        return !this.finished && this.evidenceLine >= this.line && j - this.evidenceAt < 500 && commit();
    }

    boolean commit() {
        if (this.evidenceLine >= this.lines.length - 1) {
            this.line = this.lines.length - 1;
            this.finished = true;
        } else {
            this.line = this.evidenceLine + 1;
        }
        clear();
        return true;
    }
}
