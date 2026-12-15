import os,array,subprocess,re
from pathlib import Path
src=Path(os.environ['APP'])/'core/src/test/kotlin/fi/kameraprompti/core/AlignerTest.kt'
lines=re.findall(r'^        "([a-zA-Z ]+)",',src.read_text(),re.M)[:12]
assert len(lines)==12
def render(s,speed):
 cmd=['ffmpeg','-v','error','-f','lavfi','-i','flite=voice=slt:text='+s,'-af',f'atempo={speed}','-ar','48000','-f','s16le','-']
 a=array.array('h',subprocess.check_output(cmd))
 left=next(i for i,v in enumerate(a) if abs(v)>300)
 right=len(a)-next(i for i,v in enumerate(reversed(a)) if abs(v)>300)
 return a[max(0,left-480):right].tobytes()
from functools import lru_cache
render=lru_cache(None)(render)
for case in ['normal','stereo','fast','word','line','repeat','pause','jump','long']:
 speed=1.32 if case=='fast' else 1
 script=lines*(16 if case=='long' else 1)
 pcm=bytearray();ends=[]
 for i,s in enumerate(script):
  if case=='line' and i==1 or case=='jump' and 1<=i<7:
   ends.append(-1);continue
  if case=='word' and i==1:s=s.replace('today ','')
  if case=='repeat' and i==1:s=s.replace('film this','film this film this')
  pcm+=render(s,speed)
  ends.append(round(len(pcm)/96))
  pcm+=bytes(96*(3100 if case=='pause' and i==1 else 90))
 pcm+=bytes(96000)
 if case=='stereo':
  a=array.array('h',pcm);out=array.array('h',[0])*(2*len(a));out[::2]=a;out[1::2]=a;pcm=out.tobytes()
 Path(case+'.pcm').write_bytes(pcm)
 Path(case+'.txt').write_text('\n'.join(script))
 Path(case+'.ends').write_text(' '.join(map(str,ends)))
 print(case,len(pcm)//(192 if case=='stereo' else 96),ends[:12],flush=True)

for case, pcm in [
    ('silence', bytes(960000)),
    ('unrelated', render('trees grow in the forest and the birds are singing this is a completely different story about the mountains and a river', 1) + bytes(96000)),
]:
    Path(case + '.pcm').write_bytes(pcm)
    Path(case + '.txt').write_text('\n'.join(lines))
