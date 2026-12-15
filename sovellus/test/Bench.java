import fi.kameraprompti.core.*;
import fi.kameraprompti.English;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import org.json.JSONArray;

class Bench {
 public static void main(String[] args) throws Exception {
  System.load(Path.of("libstream.so").toAbsolutePath().toString());
  var open=English.class.getDeclaredMethod("open",String.class,String.class);
  open.setAccessible(true);
  var handle=English.class.getDeclaredField("handle");handle.setAccessible(true);
  for(String name:args) {
   int ch=name.equals("stereo")?2:1;
   var lines=Files.readAllLines(Path.of(name+".txt"));
   var a=new Aligner(lines);
   var f=new Following(a);var transcript=new Transcript();
   var e=new English();
   String grammar=new JSONArray(Words.INSTANCE.grammar(String.join("\n",lines))).toString();
   long ptr=(long)open.invoke(e,"vosk-model-small-en-us-0.15",grammar);
   if(ptr==0) throw new AssertionError();
   handle.set(e,ptr);
   var pcm=ByteBuffer.wrap(Files.readAllBytes(Path.of(name+".pcm"))).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
   var converter=new PcmConverter(48000,ch);var gate=new VoiceGate();var w=new AudioWindow(3000);
   long seq=0, voice=-1000;int frame=ch==1?960:1024;
   short[] packet=new short[frame*ch]; double busy=0;
   while(pcm.remaining()>=packet.length) {
    pcm.get(packet);
    double now=pcm.position()/(48.0*ch);
    var samples=converter.convert(packet,packet.length);
    w.append(samples);if(gate.isSpeech(samples))voice=(long)now;
    if(w.getSize()<1280)continue;
    var clip=w.snapshot();w.clear();
    var start=System.nanoTime();
    var r=e.accept(1,++seq,clip);
    int before=a.getLine();
    var reason=transcript.rejection(r,(long)now-voice,a.getNeedsConfirmation());
    if(reason==null)f.accept(r); else a.resetPartial();
    double duration=(System.nanoTime()-start)/1e6;
    busy=Math.max(busy,now)+duration;
    System.out.printf(Locale.ROOT,"%s;%.1f;%.2f;%.1f;%d;%d;%s;%s%n",name,now,duration,busy,before+1,a.getLine()+1,r.getPartial()?"p":"f",reason==null?r.getText():"");
   }
   e.release();
  }
 }
}
