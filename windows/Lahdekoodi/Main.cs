using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Runtime.InteropServices;
using System.Threading.Tasks;
using System.Windows.Forms;
using NAudio.Wave;

namespace Kameraprompti {
internal sealed class Editor : Form {
    readonly TextBox script=new TextBox();
    readonly ComboBox microphones=new ComboBox();
    readonly NumericUpDown width=new NumericUpDown(), size=new NumericUpDown();
    readonly Label info=new Label(), last=new Label();
    readonly Button start=new Button();
    readonly List<int> devices=new List<int>();
    readonly Recognizer engine=new Recognizer();
    readonly List<int> keys=new List<int>();
    Overlay panel;
    Tracker tracker;
    readonly object readingLock=new object();
    Listener listener;
    int generation;
    bool busy,paused,closing,rollingBack;
    string lastHeard="";
    const string sample="Avataan ensin asiakkaan tilaus.\r\nTäältä näkee kaikki tilauksen tuotteet ja toimitustavan.\r\nTulostetaan lopuksi lähetysetiketti.\r\nNyt paketti on valmis noudettavaksi.";
    [DllImport("kernel32")] static extern bool IsProcessorFeaturePresent(uint feature);
    public Editor(){
        Text="Kameraprompti 0.3";StartPosition=FormStartPosition.CenterScreen;AutoScaleMode=AutoScaleMode.Dpi;
        Font=new Font("Segoe UI",10);BackColor=Color.FromArgb(246,247,244);
        ClientSize=new Size(728,570);MinimumSize=new Size(660,575);
        var layout=new TableLayoutPanel{Dock=DockStyle.Fill,Padding=new Padding(22,16,22,14),ColumnCount=1,RowCount=8};
        layout.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,100));
        foreach(var h in new[]{40,29,-1,31,39,46,45,52})
            layout.RowStyles.Add(new RowStyle(h<0?SizeType.Percent:SizeType.Absolute,h<0?100:h));
        Controls.Add(layout);
        layout.Controls.Add(new Label{Text="Kameraprompti",Font=new Font("Segoe UI",20,FontStyle.Bold),AutoSize=true},0,0);
        layout.Controls.Add(new Label{Text="Käsikirjoitus",AutoSize=true,Anchor=AnchorStyles.Bottom|AnchorStyles.Left},0,1);
        script.Multiline=true;script.ScrollBars=ScrollBars.Vertical;script.Dock=DockStyle.Fill;
        script.Font=new Font("Segoe UI",12);script.Text=sample;script.MaxLength=500000;
        layout.Controls.Add(script,0,2);
        layout.Controls.Add(new Label{Text="Mikrofoni",AutoSize=true,Anchor=AnchorStyles.Bottom|AnchorStyles.Left},0,3);
        var deviceRow=new TableLayoutPanel{Dock=DockStyle.Fill,ColumnCount=2,RowCount=1};
        deviceRow.ColumnStyles.Add(new ColumnStyle(SizeType.Percent,100));deviceRow.ColumnStyles.Add(new ColumnStyle(SizeType.Absolute,110));
        microphones.DropDownStyle=ComboBoxStyle.DropDownList;microphones.Dock=DockStyle.Fill;deviceRow.Controls.Add(microphones,0,0);
        var update=new Button{Text="Päivitä lista",Dock=DockStyle.Fill};update.Click+=(s,e)=>RefreshDevices();deviceRow.Controls.Add(update,1,0);
        layout.Controls.Add(deviceRow,0,4);
        var sizes=new FlowLayoutPanel{Dock=DockStyle.Fill,WrapContents=false};
        AddNumber(sizes,width,"Paneelin leveys",320,900,580,20);AddNumber(sizes,size,"Tekstin koko",16,38,24,1);
        start.Text="Aloita esitys";start.AutoSize=true;start.BackColor=Color.FromArgb(30,75,58);start.ForeColor=Color.White;
        start.FlatStyle=FlatStyle.Flat;start.Padding=new Padding(10,1,10,1);start.Click+=async(s,e)=>await Begin();
        sizes.Controls.Add(start);layout.Controls.Add(sizes,0,5);
        info.Dock=DockStyle.Fill;info.Text="Ctrl+Alt+Enter palaa editoriin. Ctrl+Alt+P tauottaa. Ctrl+Alt+↑ / ↓ vaihtaa riviä.";
        layout.Controls.Add(info,0,6);last.Dock=DockStyle.Fill;last.ForeColor=Color.FromArgb(72,80,77);layout.Controls.Add(last,0,7);
        Shown+=(s,e)=>{RefreshDevices();script.Focus();script.SelectionLength=0;};
        Resize+=(s,e)=>{if(panel!=null && !rollingBack && WindowState!=FormWindowState.Minimized)End();};
        FormClosing+=(s,e)=>{closing=true;End();};
    }
    static void AddNumber(FlowLayoutPanel p,NumericUpDown n,string label,int low,int high,int val,int step){
        p.Controls.Add(new Label{Text=label,AutoSize=true,Margin=new Padding(3,9,4,3)});
        n.Minimum=low;n.Maximum=high;n.Value=val;n.Increment=step;n.Width=62;n.Margin=new Padding(3,5,13,3);p.Controls.Add(n);
    }
    void RefreshDevices(){
        int old=microphones.SelectedIndex;devices.Clear();microphones.Items.Clear();
        try{
            for(int i=0;i<WaveInEvent.DeviceCount;i++){
                microphones.Items.Add(WaveInEvent.GetCapabilities(i).ProductName);devices.Add(i);
            }
            if(devices.Count>0)microphones.SelectedIndex=Math.Min(Math.Max(0,old),devices.Count-1);
            else last.Text="Mikrofonia ei löytynyt. Kytke mikrofoni ja päivitä lista.";
        }catch(Exception e){last.Text=e.Message;}
    }
    protected override void OnHandleCreated(EventArgs e){base.OnHandleCreated(e);Native.Exclude(Handle);}
    void RegisterKeys(){
        var codes=new[]{Keys.Return,Keys.P,Keys.Up,Keys.Down};
        for(int i=0;i<codes.Length;i++) if(Native.RegisterHotKey(Handle,i+1,0x4003,(uint)codes[i]))keys.Add(i+1);
        
    }
    protected override void WndProc(ref Message m){
        if(m.Msg==0x312 && panel!=null){
            switch(m.WParam.ToInt32()){
                case 1:End();break;
                case 2:TogglePause();break;
                case 3: MoveBy(-1);break;
                case 4: MoveBy(1);break;
            }
        }
        base.WndProc(ref m);
    }
    async Task Begin(){
        if(busy || panel!=null)return;
        if(string.IsNullOrWhiteSpace(script.Text)){last.Text="Kirjoita tai liitä luettava teksti ensin.";script.Focus();return;}
        if(microphones.SelectedIndex<0){last.Text="Valitse mikrofoni. Tarkista myös Windowsin mikrofoniasetukset.";return;}
        busy=true;start.Enabled=false;last.Text="Avataan suomenkielistä puheentunnistusta…";
        try{
            if(Environment.OSVersion.Version.Build>=19041 && !IsProcessorFeaturePresent(40))throw new InvalidOperationException("Tämä puhemoottori tarvitsee AVX2-suorittimen.");
            await Task.Run((Action)engine.Load);
            if(closing)return;
            float scale;using(var g=CreateGraphics())scale=g.DpiX/96f;
            panel=new Overlay(Screen.FromControl(this).Bounds,scale,(int)width.Value,(int)size.Value);
            tracker=new Tracker(Script.Split(script.Text,panel.Fits));
            if(tracker.Lines.Length==0)throw new InvalidOperationException("Kirjoita ensin käsikirjoitus.");
            // Set and verify display affinity before the overlay's first visible frame.
            var hwnd=panel.Handle;
            
            RegisterKeys();paused=false;lastHeard="";Listen();PaintPanel();
            WindowState=FormWindowState.Minimized;
            panel.Show();panel.VerifyCapture();last.Text="";
            if(keys.Count<4)info.Text="Osa Ctrl+Alt-pikanäppäimistä on toisen ohjelman käytössä. Pääset editoriin tehtäväpalkista.";
        }catch(Exception e){End();last.Text=Explain(e);}
        finally{busy=false;if(!closing)start.Enabled=true;}
    }
    static string Explain(Exception e){
        if(e is DllNotFoundException || e is BadImageFormatException)return "Puhemoottorin Windows-kirjasto puuttuu. Pura koko ZIP ja asenna tarvittaessa Microsoft Visual C++ Redistributable x64. Katso LUE-MINUT.txt.";
        return e.Message;
    }
    void OnUI(int version,Action action){
        if(closing||IsDisposed||!IsHandleCreated)return;
        try{BeginInvoke((Action)(()=>{if(!closing && panel!=null && generation==version)action();}));}
        catch(InvalidOperationException){}
    }
    void Listen(){
        int version=++generation;
        Listener session=null;
        session=new Listener(engine,(text,epoch)=>{
            Tracker before;
            lock(readingLock){
                if(listener!=session || session.Epoch!=epoch)return;
                before=tracker;
            }
            // Alignment may search the entire script. Keep it off the animation thread.
            var after=before.Copy();
            after.Hear(text);
            lock(readingLock){
                if(listener!=session || session.Epoch!=epoch || tracker!=before)return;
                tracker=after;
            }
            OnUI(version,()=>{
                if(listener==session && session.Epoch==epoch){lastHeard=text;PaintPanel();}
            });
        },message=>OnUI(version,()=>{End();last.Text="Mikrofoni tai tunnistus keskeytyi. "+message;}));
        lock(readingLock)listener=session;
        session.Start(devices[microphones.SelectedIndex]);
    }
    void Silence(){
        generation++;
        Listener old;
        lock(readingLock){old=listener;listener=null;}
        if(old!=null)old.Stop();
    }
    void TogglePause(){
        try{
            if(paused){Listen();paused=false;}else{Silence();paused=true;}
            PaintPanel();
        }catch(Exception e){End();last.Text=Explain(e);}
    }
    void MoveBy(int direction){
        try{
            // Invalidate results from speech captured before a manual reposition.
            if(listener!=null)listener.ResetPosition();
            lock(readingLock) {
                var moved=tracker.Copy();
                moved.Go(tracker.Line+direction);
                tracker=moved;
            }
            PaintPanel();
        }catch(Exception e){End();last.Text=Explain(e);}
    }
    void PaintPanel(){
        Tracker current;
        lock(readingLock)current=tracker;
        panel.Present(current.Lines,current.Line,paused || listener==null?null:listener.Trace);
    }
    void End(){
        if(rollingBack)return;rollingBack=true;
        try{
            Silence();
            foreach(int k in keys)Native.UnregisterHotKey(Handle,k);keys.Clear();
            if(panel!=null){panel.Close();panel.Dispose();panel=null;}
            if(!closing && WindowState==FormWindowState.Minimized){WindowState=FormWindowState.Normal;Activate();}
            if(!closing && lastHeard.Length>0)last.Text="Viimeksi kuultu: "+lastHeard;
        }finally{rollingBack=false;}
    }
}
internal static class Program {
    [STAThread] static void Main(){
        Application.EnableVisualStyles();Application.SetCompatibleTextRenderingDefault(false);
        Application.Run(new Editor());
    }
}
}
