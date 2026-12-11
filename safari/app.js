'use strict';
const $=id=>document.getElementById(id);
const draft=$('draft'),stack=$('rows'),statusText=$('status'),hear=$('heard'),btn=$('listen');
const preview=document.querySelector('.viewport'),canvas=document.querySelector('canvas'),ctx=canvas.getContext('2d');
const example='Aloitetaan päivän kahvista.\nEnsin jauhetaan pavut.\nSitten punnitaan kahvi.\nLopuksi kaadetaan kuuma vesi.';
try{draft.value=localStorage.getItem('teksti')??example;}catch{draft.value=example;}
let rows=[],keys=[],pos=0,rec=null,run=false,restartTimer=0,session=0;
let finished=false;
let used=new Map(), lastResults=new Map(),lastWidth=0,lastDraw=0,energy=0,flow=0,animation=0;
function setRow(index,animated){
  pos=Math.max(0,Math.min(rows.length-1,index));
  stack.style.transition=animated&&!matchMedia('(prefers-reduced-motion:reduce)').matches?'transform 190ms ease-in-out':'none';
  stack.style.transform='translateY(-'+pos*parseFloat(getComputedStyle(preview).height)/4+'px)';
  for(let i=0;i<stack.children.length;i++)stack.children[i].classList.toggle('active',i===pos);
  $('counter').textContent=rows.length?'Rivi '+(pos+1)+' / '+rows.length:'Ei tekstiä';
  $('prev').disabled=pos<=0;$('next').disabled=pos>=rows.length-1;
}
function layout(reset){
  const before=rows.slice(0,pos).join(' ').length;
  const width=preview.clientWidth-2;lastWidth=width;
  const size=matchMedia('(min-width:600px)').matches?23:20;
  ctx.font='500 '+size+'px -apple-system,BlinkMacSystemFont,Inter,sans-serif';
  rows=[];
  for(const sentence of draft.value.trim().split(/(?:\r?\n)+|(?<=[.!?…])\s+/u)){
    let row='';
    for(const word of sentence.trim().split(/\s+/u).filter(Boolean)){
      const joined=row?row+' '+word:word;
      if(row && ctx.measureText(joined).width>width){rows.push(row);row='';}
      if(ctx.measureText(word).width>width){
        for(const char of word){if(row&&ctx.measureText(row+char).width>width){rows.push(row);row='';}row+=char;}
      }else row=row?row+' '+word:word;
    }
    if(row)rows.push(row);
  }
  stack.replaceChildren(...rows.map(line=>{const el=document.createElement('div');el.className='line';el.textContent=line;return el;}));
  keys=rows.map(words);let index=0,n=0;
  if(!reset)while(index+1<rows.length&&n+rows[index].length<=before){n+=rows[index].length+1;index++;}
  setRow(index,false);draw(performance.now());
}
function draw(now){
  const dt=Math.min(.07,Math.max(0,(now-lastDraw)/1000));lastDraw=now;
  const w=canvas.width=384,h=canvas.height=128;
  ctx.fillStyle='#0b101b';ctx.fillRect(0,0,w,h);energy*=Math.exp(-dt*3.7);flow+=dt*energy*2.5;
  const stops=['#15d8cd','#4c77ee','#9966ef','#ed7599'];
  ctx.globalCompositeOperation='screen';
  for(let j=0;j<4;j++){
    const line=new Path2D(),g=ctx.createLinearGradient(0,0,w,0);
    stops.forEach((s,i)=>g.addColorStop(i/3,s));
    for(let i=0;i<=72;i++){const x=i/72, middle=Math.exp(-((x-.52)**2)/.065);
      const y=h*(.91-.27*middle+.034*Math.sin(x*12+j*.86-flow) +.029*Math.sin(x*19+j*.6+flow*.61)-.015*j);
      if(i===0)line.moveTo(0,y);else line.lineTo(x*w,y);}
    ctx.strokeStyle=g;ctx.lineCap='round';
    for(const width of [21,11,3]){ctx.lineWidth=width;ctx.globalAlpha=(.03+.088*energy)*(width===3?1.1:1);ctx.stroke(line);}
  }
  ctx.globalAlpha=1;ctx.globalCompositeOperation='source-over';animation=0;
  if(energy>.01)animation=requestAnimationFrame(draw);
}
function wake(){energy=Math.min(1,energy+.58);if(!animation)animation=requestAnimationFrame(draw);}
function stop(message){
  run=false;session++;clearTimeout(restartTimer);
  if(rec){const old=rec;rec=null;old.onend=null;old.onresult=null;try{old.abort();}catch{}}
  document.body.classList.remove('reading');btn.textContent='Aloita kuuntelu';statusText.textContent=message;
}
function listen(){
  const Engine=window.SpeechRecognition||window.webkitSpeechRecognition;
  if(!Engine){stop('Puheentunnistus ei ole käytettävissä. Avaa linkki suoraan Safarissa.');return;}
  if(finished){setRow(0,false);finished=false;}
  if(!rows.length){draft.focus();statusText.textContent='Kirjoita ensin luettava teksti.';return;}
  const mySession=++session;run=true;hear.textContent='';document.body.classList.add('reading');
  btn.textContent='Lopeta kuuntelu';statusText.textContent='Avataan mikrofonia…';
  let emptyRestarts=0;
  function start(){
    if(!run||session!==mySession)return;
    const engine=rec=new Engine();engine.lang='fi-FI';engine.continuous=true;engine.interimResults=true;
    used=new Map();lastResults=new Map();
    engine.onstart=()=>{if(rec===engine)statusText.textContent='Kuuntelee suomeksi';};
    engine.onspeechstart=()=>{if(rec===engine)wake();};
    engine.onresult=e=>{
      if(rec!==engine||!run)return;
      emptyRestarts=0;
      for(let i=e.resultIndex;i<e.results.length;i++){
        const result=e.results[i],str=result[0].transcript.trim(),tokens=words(str);
        if(!str)continue;
        if(lastResults.get(i)!==str){wake();lastResults.set(i,str);}
        hear.textContent='Kuultu · '+str;
        let skip=used.get(i)||0;
        while(skip<tokens.length){
          const hit=nextPosition(keys,pos,tokens.slice(skip),result.isFinal);
          if(!hit)break;
          if(hit.next>=rows.length){setRow(rows.length-1,true);finished=true;stop('Käsikirjoitus luettu');return;}
          setRow(hit.next,true);
          skip+=hit.end+1;used.set(i,skip);
        }
      }
    };
    engine.onerror=e=>{
      if(rec!==engine||!run)return;
      if(e.error==='no-speech'){statusText.textContent='Odotetaan puhetta…';return;}
      const msg={'not-allowed':'Salli puheentunnistus ja mikrofonin käyttö Safarin asetuksissa.','audio-capture':'Mikrofonia ei saatu käyttöön.','service-not-allowed':'Puheentunnistus ei ole käytössä. Tarkista Safarin ja Sirin asetukset.','network':'Yhteys puheentunnistukseen katkesi.','language-not-supported':'Suomenkielinen tunnistus ei ole käytettävissä tällä laitteella.'};
      stop(msg[e.error]||'Kuuntelu keskeytyi. Voit käynnistää sen uudelleen.');
    };
    engine.onend=()=>{if(rec!==engine||!run)return;rec=null;if(++emptyRestarts>3){stop('Kuuntelu päättyi. Käynnistä se tarvittaessa uudelleen.');return;}restartTimer=setTimeout(start,300);};
    try{engine.start();}catch{stop('Kuuntelu ei käynnistynyt. Avaa sivu Safarissa ja kokeile uudelleen.');}
  }
  start();
}
draft.addEventListener('input',()=>{finished=false;try{localStorage.setItem('teksti',draft.value);}catch{}layout(true);});
btn.onclick=()=>run?stop('Kuuntelu lopetettu'):listen();
function manual(d){finished=false;if(run){stop('Kuuntelu keskeytetty');setRow(pos+d,true);listen();}else setRow(pos+d,true);}
$('prev').onclick=()=>manual(-1);$('next').onclick=()=>manual(1);
document.addEventListener('visibilitychange',()=>{if(document.hidden&&run)stop('Kuuntelu keskeytettiin, kun vaihdoit sovellusta.');});
window.addEventListener('pagehide',()=>{if(run)stop('Kuuntelu lopetettu');});
window.addEventListener('resize',()=>{if(Math.abs(preview.clientWidth-2-lastWidth)>1)layout(false);});
layout(true);
