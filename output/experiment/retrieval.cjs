// Run from repository root: node output/experiment/retrieval.cjs
const fs=require('node:fs');
function terms(s){
 const t=new Set();
 for(const w of s.toLowerCase().match(/[a-z][a-z0-9_.+-]*|\p{Script=Han}+/gu)||[]){
  if(/^[a-z]/.test(w)||w.length<2)t.add(w);
  else for(let i=1;i<w.length;i++)t.add(w.slice(i-1,i+1));
 }
 return t;
}
const rows=[];
for(const role of ['java','web']){
 const bank=fs.readFileSync(`knowledge-base/${role}.md`,'utf8').split('\n').filter(l=>/^\| [JW]\d\d /.test(l)).map(l=>{
  const [,id,,,topic,q,r,a]=l.split('|').map(x=>x.trim());
  return {id,topic,q,a,words:terms(`${topic} 面试题：${q}\n评估要点：${r}\n参考回答：${a}`)};
 });
 if(bank.length!==50)throw Error(role);
 for(const x of bank){
  const row={id:x.id,topic:x.topic};
  for(const [name,text] of Object.entries({A:x.a,B:x.q+' '+x.a,C:x.topic+' '+x.q+' '+x.a})){
   const t=[...terms(text)];
   const top=bank.map(d=>({...d,n:t.filter(w=>d.words.has(w)).length})).sort((a,b)=>b.n-a.n||a.id.localeCompare(b.id)).slice(0,8).filter(d=>d.id!==x.id).slice(0,2);
   row[name]=top.map(d=>d.id).join(' ');
   row[name+'hit']=Number(top.some(d=>d.topic===x.topic));
  }
  rows.push(row);
 }
}
fs.writeFileSync(__dirname+'/hits.csv','\ufeff'+[Object.keys(rows[0]),...rows.map(Object.values)].map(r=>r.join(',')).join('\r\n'));
for(const set of [rows.slice(0,50),rows.slice(50),rows])console.log(['Ahit','Bhit','Chit'].map(k=>set.filter(x=>x[k]).length));
console.log(rows[0],rows.find(x=>!x.Chit),rows.filter(x=>x.Bhit&&!x.Chit).length);
