'use strict';
const words = text => text.toLocaleLowerCase('fi').match(/[\p{L}\p{N}]+/gu)||[];
function similar(a,b){
  if(a===b)return true;
  const n=Math.min(a.length,b.length), length=Math.max(a.length,b.length);
  if(n<4 || length-n>4)return false;
  let i=0;while(i<n && a[i]===b[i])i++;
  if(i>=4 && i/length>=.64)return true;
  return length-n<=1 && a.slice(i+(a.length>=b.length?1:0))===b.slice(i+(b.length>=a.length?1:0));
}
function alignment(row,heard){
  let best={count:0,last:-1,end:-1};
  for(let start=0;start<heard.length;start++){
    let at=start,count=0;
    for(let i=0;i<row.length;i++){
      let j=at;while(j<Math.min(at+4,heard.length) && !similar(row[i],heard[j]))j++;
      if(j>=Math.min(at+4,heard.length))continue;
      count++;at=j+1;
      if(count>best.count || (count===best.count&&i>best.last))best={count,last:i,end:j};
    }
  }
  return best;
}
function nextPosition(lines,pos,heard,final){
  if(!heard.length)return null;
  for(let j=pos;j<Math.min(lines.length,pos+6);j++){
    const row=lines[j],m=alignment(row,heard),near=j===pos;
    if(!row.length)continue;
    const finished=m.last===row.length-1 && m.count>=Math.min(row.length,Math.max(2,Math.ceil(Math.min(5,row.length)*.65)));
    const changedEnd=final&&near&&row.length>=4&&m.last===row.length-2&&m.count>=3;
    if((finished&&(near||m.count>=2)&&(row.length>1||final))||changedEnd)
      return {next:j+1,end:m.end};
    if(j>pos&&row.length>=2&&row[0].length+row[1].length>=8){
      for(let i=Math.max(0,heard.length-4);i<heard.length-1;i++){
        if(similar(row[0],heard[i])&&similar(row[1],heard[i+1]) && alignment(lines[pos],heard.slice(i,i+2)).count<2)
          return {next:j,end:i-1};
      }
    }
  }
  return null;
}
if(typeof module!=='undefined')module.exports={words,nextPosition};
