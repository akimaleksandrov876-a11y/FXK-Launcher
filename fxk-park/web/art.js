'use strict';

const Art = (() => {
  const icons = {
    home:'M3 10 12 3l9 7v10a1 1 0 0 1-1 1h-5v-7H9v7H4a1 1 0 0 1-1-1Z',
    cube:'M12 2 3 7v10l9 5 9-5V7ZM3 7l9 5 9-5m-9 5v10M7.5 4.5l9 5',
    sliders:'M3 6h4m4 0h10M3 12h10m4 0h4M3 18h2m4 0h12M7 4v4h4V4ZM13 10v4h4v-4ZM5 16v4h4v-4Z',
    spark:'M10 3Q11 11 19 12 11 13 10 21 9 13 1 12 9 11 10 3ZM19 2v6m-3-3h6m-2 11v4m2-2h-4',
    layers:'m2 7 10-5 10 5-10 5ZM2 12l10 5 10-5M2 17l10 5 10-5',
    settings:'M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8Zm-2-6h4l.7 2.6 1.8 1 2.4-.8L21 8.5l-1.9 1.8v3.4l1.9 1.8-2.1 3.7-2.4-.8-1.8 1L14 22h-4l-.7-2.6-1.8-1-2.4.8L3 15.5l1.9-1.8v-3.4L3 8.5l2.1-3.7 2.4.8 1.8-1Z',
    refresh:'M20 4v6h-6M4 20v-6h6m10-4a8.3 8.3 0 0 0-15-3M4 14a8.3 8.3 0 0 0 15 3',
    clear:'M3 6h18M9 6V3h6v3M6 6l1 15h10l1-15M10 10v7m4-7v7',
    folder:'M3 5h7l2 3h9v12H3ZM3 11h18', play:'M6 3 21 12 6 21Z',
    undo:'M9 5 3 11l6 6M3 11h11q7 0 7 8', arrow:'M4 12h16m-6-6 6 6-6 6', next:'M9 5l7 7-7 7',
    back:'M20 12H4m7-7-7 7 7 7', send:'M12 20V4m-7 7 7-7 7 7', stop:'M6 6h12v12H6Z',
    cloud:'M7 18a5 5 0 1 1-1-9 6.2 6.2 0 0 1 12 1 4 4 0 0 1 0 8Z',
    moon:'M21 13a9 9 0 1 1-10-10 8 8 0 0 0 10 10Z',
    star:'m12 2 2.8 6.5L22 10l-5 5 .9 7-5.9-3.7L6 22l1-7-5-5 7-1.5Z',
    wings:'M12 18C5 18 2 10 2 4c6 3 10 4 10 14Zm0 0c7 0 10-8 10-14-6 3-10 4-10 14Zm-8-7 4 1m12-1-4 1',
    check:'M4 13l5 5L20 6', download:'M12 3v12m-5-5 5 5 5-5M4 15v5h16v-5',
    clock:'M3 12a9 9 0 1 1 18 0 9 9 0 0 1-18 0Zm9-5v5l4 2',
    speed:'M3 18a10 10 0 1 1 18 0ZM12 14l5-5M6 12h1m5-6v1m-1 8a1 1 0 1 1 2 0 1 1 0 0 1-2 0',
    lock:'M6 10h12v11H6Zm2 0V7a4 4 0 0 1 8 0v3m-4 4v3',
    snow:'M12 2v20M3 7l18 10M3 17 21 7M9 4l3 3 3-3M9 20l3-3 3 3M3 10l4-1-1-4m15 9-4 1 1 4M6 19l1-4-4-1m15-9-1 4 4 1',
    sun:'M7 12a5 5 0 1 1 10 0 5 5 0 1 1-10 0ZM12 2v2m0 16v2M2 12h2m16 0h2M5 5l1 1m12 12 1 1m0-14-1 1M6 18l-1 1'
  };
  function icon(name) {
    const ns='http://www.w3.org/2000/svg';
    const svg=document.createElementNS(ns,'svg'), path=document.createElementNS(ns,'path');
    svg.setAttribute('viewBox','0 0 24 24'); svg.setAttribute('aria-hidden','true');
    path.setAttribute('d',icons[name] || icons.spark);
    if (name==='play' || name==='stop') path.setAttribute('fill','currentColor');
    svg.append(path); return svg;
  }

  // Render the landscape once. Only the small assistant sphere needs a frame loop.
  function landscape(canvas) {
    const c=canvas.getContext('2d'), w=canvas.width, h=canvas.height, water=361;
    let seed=884;
    const rand=()=> (seed=Math.imul(1664525,seed)+1013904223>>>0)/4294967296;
    const {sin,cos,abs,exp,PI}=Math;
    function gradient(x,y,u,v,stops) {
      const g=c.createLinearGradient(x,y,u,v); stops.forEach((k,i)=>g.addColorStop(i/(stops.length-1),k));return g;
    }
    function box(x,y,width,height,color) {c.fillStyle=color;c.fillRect(x,y,width,height);}
    function glow(x,y,r,color) {
      const g=c.createRadialGradient(x,y,0,x,y,r);g.addColorStop(0,color);g.addColorStop(1,'#00000000');box(x-r,y-r,2*r,2*r,g);
    }
    function polygon(points,color) {
      c.fillStyle=color;c.beginPath();c.moveTo(...points[0]);for (let i=1;i<points.length;i++) c.lineTo(...points[i]);c.fill();
    }
    box(0,0,w,h,gradient(0,0,0,water,['#101033','#382478','#8056b1','#ffb6b1']));
    c.globalCompositeOperation='screen';
    glow(1083,166,337,'#db7cffbb');glow(723,190,315,'#2f86d080');
    for(let k=0;k<3;k++) for(let x=0;x<w;x+=2){
      const f=x/145, phase=f*.67+1.65*k, t=.5+.5*cos(phase*5+.8*sin(f*2));
      let y=173+42*sin(f*1.35+k*.57)+67*sin(phase+k)+11*sin(f*3.1+2*k)+rand()*3;
      if(k===2)y-=77;
      const col=k===1?'#87f9e7':k===2?'#a787fc':'#82aaff';
      c.globalAlpha=(.09+.18*t+.11*rand()+.07*sin(x*.052))*Math.min(1,x/500);
      box(x,y-248,2,260,gradient(x,y-205,x+10,y+10,[col+'00',col+'0d',col+'5c',col+'cb',col+'fc',col+'00']));
    }
    c.globalAlpha=1;
    for(let i=0;i<830;i++){
      let x=rand()*w,y=rand()*296,r=rand();
      c.globalAlpha=.25+.74*rand();box(x,y,r*2,r*2,'#effaff');
      if (r>.966){glow(x,y,10,'#9ffaffcc');box(x-3,y,7,1,'#dcffff');box(x,y-3,1,7,'#dcffff');}
    }
    c.globalAlpha=1;
    for(const [x,y,z] of [[680,110,110],[851,56,59],[1267,123,88]]){
      polygon([[x,y],[x+z,y-.42*z],[x+1,y+2]],gradient(x,y,x+z,y,['#ffffff','#a4e0ff00']));glow(x,y,6,'#ffffff');
    }
    const mx=1024,my=153;
    glow(mx,my,138,'#ffcc9c');glow(mx,my,96,'#ffdcad');
    c.globalCompositeOperation='source-over';
    c.beginPath();c.arc(mx,my,60,0,2*PI);c.fillStyle=gradient(mx,my-60,mx,my+60,['#fffde5','#ffddce']);c.fill();
    c.strokeStyle='#fffce45a';c.lineWidth=1.2;
    for(let i=1;i<=3;i++){c.beginPath();c.arc(mx,my,61+9*i,0,2*PI);c.stroke();}
    for(let j=0;j<13;j++){
      let x=rand()*w, y=rand()*84+172;
      for(let k=0;k<6;k++) box(x+rand()*90,y-1.6*k,rand()*144,1+rand()*4,'#ffdfef30');
    }
    function pine(x,y,size,color) {
      const s=size/60;
      box(x-s,y-size,2*s,size,color);
      for(let i=0;i<8;i++) {
        let r=s*(3+i*1.42),cy=y-size+size*.103*i;
        polygon([[x,cy],[x+r,cy+size*.22],[x+r*.25,cy+size*.2],[x+1,cy+size*.235],[x-r,cy+size*.22]],color);
        if(s>1)for(let k=-1;k<2;k+=2)box(x+k*r*.82-s*.5,cy+size*.19,s,2*s,color);
      }
    }
    function mountains(level, amp, frequency, base, top, forest) {
      let jitter=0;
      const grad=gradient(0,level-amp,0,water,[top,base]);
      for(let x=0;x<w;x+=3){
        const t=x/frequency;
        jitter=jitter*.9+(rand()-.48)*4;
        let y=level+amp*(.52*sin(t+1.1)+.26*sin(2.35*t)+.14*cos(6*t)+.07*cos(11*t))+jitter;
        y+=34*exp(-(((x-mx)/150)**2));
        box(x,y,3.2,water-y,grad);
        if (forest && rand()>.22) pine(x,y+5,7+rand()*forest,top);
      }
    }
    mountains(232,64,84,'#bc7db1','#745694',0);
    mountains(269,58,53,'#815b9e','#453878',0);
    mountains(283,34,69,'#5b497e','#352e69',16);
    mountains(316,29,114,'#483965','#211e48',31);
    box(0,water,w,h-water,gradient(0,water,0,h,['#a58fcf','#7155a7','#241f57','#0c1135']));
    c.globalAlpha=.54;
    for(let y=water;y<h;y+=2){let d=y-water; c.drawImage(canvas,0,water-d*1.17-2,w,2,2*(rand()-.5)*(d/8+2),y,w,2);}
    c.globalAlpha=1;
    for(let i=0;i<1660;i++){
      const y=water+rand()*(h-water),x=rand()*w;
      box(x,y,rand()*43,rand()*2,Math.abs(x-mx)<8+rand()*(y-water+24)?'#ffcbe289':rand()>.5?'#c0c1fe52':'#1c13456b');
    }
    function bank(x0, x1, slope, floor, color, treeSize) {
      for(let x=x0;x<x1;x+=5) {
        const distance=slope>0 ? x1-x : x-x0;
        const edge=1-exp(-distance/105),bottom=395+53*edge+edge*10*sin(x*.022)+rand()*3;
        const y=Math.min(bottom,395-edge*(395-floor-slope*(x-x0)+7*sin(x*.036)+4*cos(x*.075)+rand()*5));
        box(x,y,6,bottom-y,color);
        if(rand()>.38)pine(x,y+3,treeSize*(.14+.81*rand())*edge,color);
        for(let k=0;k<13;k++)box(x+rand()*10-4,bottom+rand()*edge*88,rand()*13,2,'#10102c77');
        if(rand()>.7)box(x,bottom+rand()*4,4+rand()*25,1,'#e9d8ff88');
      }
    }
    bank(0,791,.18,251,'#161933',118);bank(1187,w,-.26,398,'#171933',102);
    const island='#11132b';
    polygon([[724,389],[768,369],[835,372],[917,385],[957,395],[934,401],[698,404],[673,398]],island);
    for(const [x,y,s] of [[710,393,84],[742,390,113],[782,380,70],[896,390,67],[923,392,50]])pine(x,y,s,island);
    box(797,340,83,46,island);box(861,300,9,49,island);
    polygon([[785,349],[828,299],[862,333],[886,351]],'#181535');
    polygon([[828,299],[856,310],[892,351],[864,350]],'#423058');
    for(let i=0;i<11;i++){
      box(783+i*4,346-i*4.6,8,6,island);box(830+i*4,300+i*4.6,7,5,'#8e5c85');
    }
    for(let i=0;i<12;i++)box(866+Math.sin(i)*3+i*2,291-i*6,6+i,4,'#fbe2ff50');
    for(let [x,y] of [[807,356],[841,355],[860,355],[821,330]]){
      glow(x+4,y+7,26,'#f78842bd');box(x,y,10,13,'#ffe596');box(x+4,y,1,13,island);box(x,y+6,10,1,island);
      for(let i=0;i<29;i++)box(x-9+rand()*20,405+rand()*44,rand()*17,1,'#ffba6a77');
    }
    for(let x=0;x<w;x+=4){
      const y=h-abs(x-953)*.31+94+10*sin(x*.026)+8*rand();if(y<h)box(x,y,5,h-y,'#0e1022');
    }
    for(const [x,y,r] of [[621,524,170],[585,519,224],[1287,525,183],[1369,512,303],[1401,528,178]])pine(x,y,r,'#0b0e20');
    for(let i=0;i<160;i++){
      const x=rand()*w,y=rand()*180+340,r=rand()*2.4;
      if(x<644||x>1248){glow(x,y,6*r,'#9dffd884');box(x,y,r,r,'#c6ffbf');}
    }
  }

  const orbs = [];
  let motion=!matchMedia('(prefers-reduced-motion: reduce)').matches, last=0, frame=0;
  function sphere(canvas,time) {
    const c=canvas.getContext('2d'), d=canvas.width;
    const {PI,sin,cos}=Math;
    c.setTransform(d/220,0,0,d/220,d*.5,d*.5); c.clearRect(-110,-110,220,220);
    const aura=c.createRadialGradient(0,0,10,0,0,110);
    aura.addColorStop(0,'#74a9fa33');aura.addColorStop(.56,'#7766ff4a');aura.addColorStop(1,'#777aff00');
    c.fillStyle=aura; c.fillRect(-110,-110,220,220);
    const ink=c.createLinearGradient(-61,-55,56,64);
    ['#bffaff','#51deb6','#6fb6fa','#9665ff','#ffa7f9'].forEach((color,i)=>ink.addColorStop(i/4,color));
    c.globalCompositeOperation='lighter'; c.strokeStyle=ink;
    for (let i=0;i<34;i++) {
      c.lineWidth=i%8===0?1.4:.72;c.globalAlpha=i%8===0?.66:.26;
      c.beginPath();
      const t=i/34*2*PI;
      for (let k=0;k<=108;k++) {
        const a=k/108*2*PI,
          b=t+.61*sin(a*3+time),r=56+10*cos(b*2-a*3+time)+7*sin(2*a+t)+6*cos(b+.6*time),
          x=cos(a)*r+4*cos(3*a+t), y=sin(a)*r+9*sin(2*a+t+time);
        if(k===0)c.moveTo(x,y);else c.lineTo(x,y);
      }
      c.stroke();
    }
    c.globalAlpha=.98;
    for(let i=0;i<34;i++) {
      const a=2.39996*i+time*(.08+i*.003),r=79+11*Math.sin(a*5+i);
      c.fillStyle=i%4===0?'#cdffe8':'#b9a5ff'; const size=i%6===0?2.7:1.3;c.fillRect(r*cos(a),r*sin(a),size,size);
    }
    c.fillStyle='#e2fffb';
    c.beginPath(); c.moveTo(0,-20);c.quadraticCurveTo(1,-1,18,0);c.quadraticCurveTo(1,1,0,20);c.quadraticCurveTo(-1,1,-18,0);c.quadraticCurveTo(-1,-1,0,-20);c.fill();
    c.globalAlpha=1;c.globalCompositeOperation='source-over';
  }
  function animate(next) {
    frame=0;
    if (document.hidden) return;
    if (next-last>37 || next===0) {
      for(const orb of orbs) if(orb.offsetWidth) sphere(orb,next*.0006);
      last=next;
    }
    if (motion && orbs.some(o=>o.offsetWidth)) frame=requestAnimationFrame(animate);
  }
  function resume() {cancelAnimationFrame(frame);animate(0);}
  function setMotion(enabled){motion=enabled;document.body.classList.toggle('still',!motion);resume();}
  function init(){
    document.querySelectorAll('[data-icon]').forEach(el=>el.replaceWith(icon(el.dataset.icon)));
    orbs.push(...document.querySelectorAll('.orb'));
    document.addEventListener('visibilitychange',resume); setMotion(motion);
  }
  return {icon,init,landscape,resume,setMotion, motion:()=>motion};
})();
