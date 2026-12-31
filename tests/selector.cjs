const fs = require('fs');
const vm = require('vm');
const assert = require('assert');
const code = fs.readFileSync('app/src/main/assets/select.js','utf8');
const ig = 'https://www.instagram.com/p/ABC/';
const photo = 'https://cdninstagram.com/i.jpg';
const clip = 'https://video.cdninstagram.com/movie.mp4';
const tt = 'https://m.tiktok.com/@marina/video/123';
let count = 0;
const check = x=>{ assert.ok(x); ++count; };
function evaluate({page=ig, media=[], auto=false, meta={}, rehydrated=null}={}) {
 const doc = {baseURI:page,querySelector(q) {
   if (q==='script[id="__UNIVERSAL_DATA_FOR_REHYDRATION__"]' && rehydrated)
     return {textContent:JSON.stringify(rehydrated)};
   const key = q.match(/^meta\[property="og:(.+)"\]$/)?.[1];
   return meta[key] ? {content:meta[key]} : null;
 },querySelectorAll(q){
    if(q==='img,video') return media;
    if(q==='meta[property="og:image"]') return meta.image ? [1] : [];
    return [];
 }};
 const world = {window:null,location:new URL(page),URL,document:doc,innerWidth:390,innerHeight:740,getComputedStyle:()=>({display:'block',opacity:1,visibility:'visible'})};
 const result=vm.runInNewContext('((rivaAuto)=>\n'+code+'\n)('+auto+')',world,{timeout:1000});
 return result;
}
function item(src, tag='IMG', options={}) {
 const attrs = {src:src};
 return {tagName:tag, currentSrc:src, naturalWidth:1080,naturalHeight:1440, width:390, height:520, videoWidth:1080, videoHeight:1440,
     querySelectorAll:()=>[], hasAttribute:key=>key in attrs, getAttribute:key=>attrs[key] ?? null, closest:()=>null,
     getBoundingClientRect:()=>({left:0,top:80,right:390,bottom:600,width:390,height:520}), ...options};
}
let result=evaluate({media:[item(photo)]}); check(result.items.length===1 && result.items[0].url===photo);
result=evaluate({media:[item(photo)],auto:true}); check(result.uncertain===false && result.items.length===1 && result.items[0].width===1080 && result.location===ig);
result=evaluate({media:[item(photo,'IMG',{srcset:'https://cdninstagram.com/low.jpg 240w, https://cdninstagram.com/high.jpg 2160w'})],auto:true}); check(result.items[0].url==='https://cdninstagram.com/high.jpg');
result=evaluate({media:[item(photo),item(clip,'VIDEO')],auto:true}); check(!result.uncertain && result.items[0].url===clip && result.items[0].kind==='video');
result=evaluate({media:[item('blob:https://www.instagram.com/post','VIDEO')],auto:true}); check(result.blob && result.uncertain && result.items.length===0);
result=evaluate({media:[item('https://cdninstagram.com/master.m3u8','VIDEO')],auto:true}); check(result.blob && result.items.length===0);
result=evaluate({media:[item('https://outside.invalid/f.jpg')]}); check(result.items.length===0);
result=evaluate({media:[item('https://cdninstagram.com.evil.invalid/f.jpg')]}); check(result.items.length===0);
result=evaluate({media:[item('http://cdninstagram.com/f.jpg')]}); check(result.items.length===0);
result=evaluate({page:'https://www.instagram.com/accounts/login/',media:[item(photo)],auto:true}); check(result.login && result.items.length===0);
result=evaluate({page:'https://www.instagram.com/share/ABC/',media:[item(photo)],auto:true}); check(result.uncertain && result.items.length===0);
result=evaluate({page:'https://www.instagram.com/reel/ABC/',media:[item(photo)],auto:true}); check(result.uncertain && result.items.length===0);
result=evaluate({page:tt,media:[item('https://s.tiktokcdn.com/video.mp4','VIDEO')]}); check(result.items[0].kind==='video');
result=evaluate({page:tt,media:[item('https://s.tiktokcdn.com/video.mp4','VIDEO')],auto:true}); check(result.uncertain && result.items.length===0);
result=evaluate({media:[item(photo)],auto:true,meta:{url:'https://www.instagram.com/p/OTHER/'}}); check(result.uncertain && result.items.length===0);
result=evaluate({media:[item(photo),item(photo)],auto:true}); check(result.uncertain && result.items.length===0);
// The active slide and a full sibling. A virtualized third slide must disallow automatic saving.
const strip = {children:[],getAttribute:()=>null};
for(let i=0; i<2; ++i) {
 const rect = () => ({left:390*i, right:390*i+390, top:80, bottom:600,width:390,height:520});
 const slide = {tagName:'LI',parentElement:strip,getBoundingClientRect:rect,getAttribute:()=>null,closest:()=>null};
 const media = item(photo+'?slide='+i,'IMG',{
    getBoundingClientRect:rect,closest:s=>s.includes('.swiper-slide')?slide:null
 });
 slide.querySelectorAll = () => [media];
 strip.children.push(slide);
}
const pair=strip.children.flatMap(s=>s.querySelectorAll());
result=evaluate({media:pair,auto:true});
check(result.items.length===2 && !result.uncertain && result.items[0].visible && !result.items[1].visible);
strip.getAttribute=k=>k==='aria-setsize'?'3':null;
result=evaluate({media:pair,auto:true});
check(result.uncertain);
result=evaluate({media:pair,auto:false});
check(result.items.length===2);
const story='https://www.instagram.com/stories/riva/1234/';
result=evaluate({page:story,media:[item(photo)],auto:true,meta:{url:story}});
check(!result.uncertain && result.items.length===1 && result.items[0].url===photo);
result=evaluate({page:story,media:[item(photo)],auto:true,meta:{url:story.replace('1234','4567')}});
check(result.uncertain && result.items.length===0);
result=evaluate({page:ig,media:[],auto:true,meta:{url:ig,image:photo,'image:height':'1350','image:width':'1080',type:'instapp:photo'}});
check(result.items.length===1 && !result.uncertain && result.items[0].url===photo);
const tid='6972173275744996614', page='https://www.tiktok.com/@person/video/'+tid;
const mp4='https://v16-webapp-prime.tiktok.com/clip.mp4', film=item(mp4,'VIDEO');
result=evaluate({page,auto:true,media:[film],meta:{url:page}});
check(result.items.length===1 && result.items[0].url===mp4 && !result.uncertain);
result=evaluate({page,auto:true,media:[film],meta:{url:page+'1'}});
check(result.items.length===0 && result.uncertain);
result=evaluate({page,auto:true,media:[film]});
check(result.items.length===0 && result.uncertain);
const album=page.replace('/video/','/photo/');
result=evaluate({page:album,auto:true,media:[item('https://p16.tiktokcdn.com/cover.jpg')],meta:{url:album}});
check(result.items.length===0 && result.uncertain);
result=evaluate({page:'https://www.tiktok.com/login?lang=it',auto:true,media:[film]});
check(result.items.length===0 && result.login);
const data={id:tid,video:{playAddr:mp4},author:'sample',music:{title:'sample'}};
const rehydrated={__DEFAULT_SCOPE__:{'webapp.reflow.video.detail':{statusCode:0,itemInfo:{itemStruct:data}}}};
result=evaluate({page,auto:true,rehydrated});
check(result.ttItem.id===tid && result.ttItem.video.playAddr===mp4 && !result.ttItem.author && !result.ttItem.music);
data.id+='4';
result=evaluate({page,auto:true,rehydrated});
check(result.uncertain && !result.ttItem);
console.log('OK '+count+' selector checks');

