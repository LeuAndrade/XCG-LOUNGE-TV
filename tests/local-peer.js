// Real WebRTC loopback, without an Xbox account. Serve a synthetic clock from a local peer.
const {chromium}=require('playwright');
const fs=require('fs');
(async()=>{
 const browser=await chromium.launch({executablePath:process.env.CHROME||'/usr/bin/chromium',args:['--no-sandbox','--allow-loopback-in-peer-connection','--disable-features=WebRtcHideLocalIpsWithMdns','--autoplay-policy=no-user-gesture-required']});
 try {
 const page=await browser.newPage();
 page.on('console',m=>console.log(m.text()));page.on('pageerror',e=>console.error(e));
 await page.addInitScript(()=>{
  window.events=[];
  window.Host={event:(name,value)=>{console.log(name,name==='fail'?value:'');events.push([name,value])}};
 });
 await page.route("https://localhost/",r=>r.fulfill({contentType:"text/html",body:fs.readFileSync(__dirname+"/../assets/rtc.html","utf8")}));await page.goto("https://localhost/");
 await page.evaluate(async()=>{
  const receiver=new RTCPeerConnection();window.receiver=receiver;
  const canvas=document.createElement('canvas');canvas.width=640;canvas.height=360;
  const ctx=canvas.getContext('2d');
  setInterval(()=>{ctx.clearRect(0,0,640,360);ctx.fillText(String(Date.now()),10,30)},50);
  const source=canvas.captureStream(20);receiver.addTrack(source.getVideoTracks()[0],source);
  receiver.ondatachannel=e=>{if(e.channel.label==='message')e.channel.onmessage=m=>e.channel.send(m.data)};
  receiver.onicecandidate=e=>{if(e.candidate)ice([e.candidate.toJSON()])};
  await begin();await receiver.setRemoteDescription({type:'offer',sdp:events.find(e=>e[0]==='offer')[1]});
  const d=await receiver.createAnswer();await receiver.setLocalDescription(d);await answer(d.sdp);
 });
 await page.waitForFunction(()=>events.some(e=>e[0]==='ice'));
 await page.evaluate(async()=>{if(!candidates.length)throw new Error('No local ICE candidates');for(let candidate of JSON.parse(events.find(e=>e[0]==='ice')[1]))await receiver.addIceCandidate(candidate);pc.onconnectionstatechange=()=>console.log(pc.connectionState)});
 await page.waitForFunction(()=>events.some(e=>e[0]==='play')&&events.some(e=>e[0]==='open'));
 await page.evaluate(async()=>{tx('message','loopback',false);await stats()});
 await page.waitForFunction(()=>events.some(e=>e[0]==='msg'&&e[1]==='loopback'));
 console.log(await page.evaluate(()=>({width:video.videoWidth,height:video.videoHeight,events:events.map(e=>e[0])})));
 }finally{await browser.close()}
})().catch(e=>{console.error(e);process.exitCode=1});
