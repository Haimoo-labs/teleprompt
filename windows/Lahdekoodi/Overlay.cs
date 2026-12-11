using System;
using System.Drawing;
using System.Drawing.Drawing2D;
using System.Diagnostics;
using System.Runtime.InteropServices;
using System.Windows.Forms;

namespace Kameraprompti {
internal static class Native {
    [DllImport("user32",SetLastError=true)] static extern bool SetWindowDisplayAffinity(IntPtr hwnd,uint affinity);
    [DllImport("user32",SetLastError=true)] static extern bool GetWindowDisplayAffinity(IntPtr hwnd,out uint affinity);
    [DllImport("user32")] public static extern bool RegisterHotKey(IntPtr hwnd,int id,uint modifiers,uint key);
    [DllImport("user32")] public static extern bool UnregisterHotKey(IntPtr hwnd,int id);
    [DllImport("user32")] public static extern bool SetLayeredWindowAttributes(IntPtr hwnd,uint color,byte alpha,uint flags);
    public static bool Exclude(IntPtr hwnd){
        uint read;
        return Environment.OSVersion.Version.Build>=19041 &&
            SetWindowDisplayAffinity(hwnd,0x11) && GetWindowDisplayAffinity(hwnd,out read) && read==0x11;
    }
}
internal sealed class Overlay : Form {
    const int RowCount = 4;
    readonly Font readingFont, statusFont;
    readonly Timer timer = new Timer { Interval = 15 };
    readonly Stopwatch clock = Stopwatch.StartNew();
    readonly ReadingMotion motion = new ReadingMotion();
    readonly int inset, textX, rowHeight, footerHeight, waveWidth;
    readonly float[] levels=new float[VoiceTrace.Bars];
    readonly float[] lastDrawnLevels=new float[VoiceTrace.Bars];
    VoiceTrace trace;
    bool excluded = true, finished;
    string[] lines = new string[0];
    static readonly Color PanelColor = Color.FromArgb(30, 34, 34);
    static readonly Color BandColor = Color.FromArgb(46, 53, 50);
    static readonly Color[] TextColors = {
        Color.FromArgb(249, 247, 237), Color.FromArgb(202, 207, 200),
        Color.FromArgb(173, 181, 174), Color.FromArgb(148, 159, 151)
    };
    static readonly TextFormatFlags TextFlags = TextFormatFlags.NoPadding |
        TextFormatFlags.NoPrefix | TextFormatFlags.SingleLine | TextFormatFlags.VerticalCenter;
    public Overlay(Rectangle bounds, float scale, int width, int pointSize) {
        FormBorderStyle = FormBorderStyle.None;
        StartPosition = FormStartPosition.Manual;
        ShowInTaskbar = false;
        TopMost = true;
        AutoScaleMode = AutoScaleMode.None;
        DoubleBuffered = true;
        BackColor = PanelColor;
        // All four lines share a font and left edge, so promotion never reflows a word.
        readingFont = new Font("Segoe UI", pointSize * scale, FontStyle.Regular, GraphicsUnit.Pixel);
        statusFont = new Font("Segoe UI", 13 * scale, FontStyle.Regular, GraphicsUnit.Pixel);
        inset = Math.Max(8, (int)(12 * scale));
        textX = inset * 2;
        waveWidth = Math.Max(36, (int)Math.Round(48 * scale));
        rowHeight = readingFont.Height + Math.Max(4, (int)(5 * scale));
        footerHeight = statusFont.Height + inset;
        int w = Math.Min(bounds.Width, Math.Max((int)(320 * scale), (int)(width * scale)));
        Bounds = new Rectangle(bounds.Left + (bounds.Width - w) / 2, bounds.Top + Math.Max(3,(int)(5*scale)), w, PanelHeight);
        UpdateShape();
        timer.Tick += (sender, args) => {
            bool moving=motion.Running;
            motion.Advance(clock.ElapsedMilliseconds);
            bool updated=SampleVoice();
            if(moving) Invalidate();
            else if(updated) Invalidate(WaveBounds);
            UpdateTimer();
        };
    }
    int PanelHeight { get { return inset * 2 + rowHeight * RowCount + (excluded ? 0 : footerHeight); } }
    int TextWidth { get { return ClientSize.Width - textX - waveWidth - inset * 3; } }
    Rectangle WaveBounds {
        get { return new Rectangle(ClientSize.Width-inset*2-waveWidth, inset, waveWidth, rowHeight); }
    }
    void UpdateTimer() {
        if(!motion.Running && trace==null){timer.Stop();return;}
        int interval=motion.Running?15:30;
        if(timer.Interval!=interval)timer.Interval=interval;
        if(!timer.Enabled)timer.Start();
    }
    bool SampleVoice() {
        if(trace==null)return false;
        trace.Sample(VoiceTrace.Now,levels);
        bool changed=false;
        for(int i=0;i<levels.Length;i++){
            if(Math.Abs(levels[i]-lastDrawnLevels[i])>0.012f){
                changed=true;
                break;
            }
        }
        if(changed)Array.Copy(levels,lastDrawnLevels,levels.Length);
        return changed;
    }
    static GraphicsPath Rounded(RectangleF rect,float radius) {
        float d=Math.Min(radius*2,Math.Min(rect.Width,rect.Height));
        var path=new GraphicsPath();
        path.AddArc(rect.Left,rect.Top,d,d,180,90);
        path.AddArc(rect.Right-d,rect.Top,d,d,270,90);
        path.AddArc(rect.Right-d,rect.Bottom-d,d,d,0,90);
        path.AddArc(rect.Left,rect.Bottom-d,d,d,90,90);
        path.CloseFigure();
        return path;
    }
    void UpdateShape() {
        using(var path=Rounded(new RectangleF(0,0,Width,Height),inset*1.5f))
            Region=new Region(path);
    }
    protected override bool ShowWithoutActivation { get { return true; } }
    protected override CreateParams CreateParams {
        get { var cp = base.CreateParams; cp.ExStyle |= 0x08000000 | 0x80 | 0x20 | 0x80000; return cp; }
    }
    protected override void OnHandleCreated(EventArgs e) {
        base.OnHandleCreated(e);
        Native.SetLayeredWindowAttributes(Handle, 0, 255, 2);
        Native.Exclude(Handle);
    }
    public void VerifyCapture() {
        excluded = Native.Exclude(Handle);
        Height = PanelHeight;
        UpdateShape();
        Invalidate();
    }
    public bool Fits(string s) {
        return TextRenderer.MeasureText(s, readingFont, new Size(100000, 1000), TextFlags).Width
            <= TextWidth;
    }
    public void Present(string[] script, int line, VoiceTrace microphone) {
        lines = script;
        if(trace!=microphone) {
            trace=microphone;
            Array.Clear(levels,0,levels.Length);
            Array.Clear(lastDrawnLevels,0,lastDrawnLevels.Length);
        }
        finished = line == script.Length;
        motion.Request(line, clock.ElapsedMilliseconds);
        UpdateTimer();
        Invalidate();
    }
    static Color Blend(Color a, Color b, double t) {
        return Color.FromArgb((int)Math.Round(a.R + (b.R - a.R) * t),
            (int)Math.Round(a.G + (b.G - a.G) * t), (int)Math.Round(a.B + (b.B - a.B) * t));
    }
    static Color RowColor(double distance) {
        double index = Math.Min(3, Math.Abs(distance));
        int first = (int)index;
        return Blend(TextColors[first], TextColors[Math.Min(3, first + 1)], index - first);
    }
    string TextAt(int line) {
        if (line < lines.Length) return lines[line];
        if (line == lines.Length && finished) return "Valmis.";
        return "";
    }
    void DrawVoice(Graphics g) {
        var bounds=WaveBounds;
        float step=bounds.Width/(float)VoiceTrace.Bars;
        float center=bounds.Top+bounds.Height/2f;
        Color color=trace==null?Color.FromArgb(221,185,116):Color.FromArgb(169,211,183);
        using(var pen=new Pen(color,Math.Max(2,step*0.52f))) {
            pen.StartCap=LineCap.Round;pen.EndCap=LineCap.Round;
            if(trace==null) {
                float x=bounds.Left+bounds.Width/2f;
                g.DrawLine(pen,x-step*0.6f,center-step,x-step*0.6f,center+step);
                g.DrawLine(pen,x+step*0.6f,center-step,x+step*0.6f,center+step);
                return;
            }
            for(int i=0;i<levels.Length;i++){
                float x=bounds.Left+(i+0.5f)*step;
                float taper=(float)(0.5+0.5*Math.Sin(Math.PI*(i+0.5)/levels.Length));
                float half=0.1f+levels[i]*taper*bounds.Height*0.30f;
                g.DrawLine(pen,x,center-half,x,center+half);
            }
        }
    }
    protected override void OnPaint(PaintEventArgs e) {
        base.OnPaint(e);
        Graphics g = e.Graphics;
        int w = ClientSize.Width;
        g.SmoothingMode=SmoothingMode.AntiAlias;
        using(var outline=Rounded(new RectangleF(0.7f,0.7f,w-1.4f,Height-1.4f),inset*1.5f))
        using(var border=new Pen(Color.FromArgb(81,89,83),1))
            g.DrawPath(border,outline);
        using(var band=Rounded(new RectangleF(inset,inset,w-2*inset,rowHeight),inset*0.70f))
        using(var brush=new SolidBrush(BandColor))
            g.FillPath(brush,band);
        DrawVoice(g);

        // Clip at the reading band, so the spoken line disappears behind its top edge.
        var saved = g.Save();
        g.SetClip(new Rectangle(textX, inset, TextWidth, RowCount * rowHeight),CombineMode.Intersect);
        double position = motion.Position;
        int first = Math.Max(0, (int)Math.Floor(position));
        for (int line = first; line <= first + RowCount && line <= lines.Length; line++) {
            double slot = line - position;
            int y = inset + (int)Math.Round(slot * rowHeight);
            Color background = slot < 0.5 ? BandColor : PanelColor;
            Color color = Blend(background, RowColor(slot), motion.Opacity);
            TextRenderer.DrawText(g, TextAt(line), readingFont,
                new Rectangle(textX, y, TextWidth, rowHeight), color,
                TextFlags | TextFormatFlags.PreserveGraphicsClipping | TextFormatFlags.EndEllipsis);
        }
        g.Restore(saved);
        if (!excluded)
            TextRenderer.DrawText(g, "Näkyminen jaossa mahdollista", statusFont,
                new Rectangle(textX, inset + RowCount * rowHeight, w - textX, footerHeight),
                Color.FromArgb(255, 188, 143), TextFlags);
    }
    protected override void Dispose(bool disposing) {
        if (disposing) { timer.Dispose(); readingFont.Dispose(); statusFont.Dispose(); }
        base.Dispose(disposing);
    }
}
}
