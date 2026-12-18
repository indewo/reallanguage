// Render the same rig as the interactive design. API 26+ can draw each frame
// directly from one small bitmap, without a WebView, network, or JS runtime.
const fs = require('node:fs')
const path = require('node:path')
const T = require('three')
const sharp = require('sharp')
const createGuide = require('./guide-avatar.js')
const dir = path.resolve(__dirname, '../../../apps/android/app/src/main/assets/tutor')
const columns = 7, rows = 6, width = 264, height = 172
const gl = require('gl')(width*2,height*2,{alpha:true,preserveDrawingBuffer:true})
const canvas = {width:width*2,height:height*2,clientWidth:width,clientHeight:height,addEventListener(){},removeEventListener(){}}
const renderer = new T.WebGLRenderer({canvas,context:gl,alpha:true,antialias:true})
const pixels = Buffer.alloc(width*height*16)
const actions = { wave:'intro', point:'point', listen:'listen', encourage:'hint', praise:'right', rest:'rest', talk:'rest' }
// Independent paths from neutral. Playback chooses an event and its timing, not
// a fixed cycle. Speech rows are facial expressions, columns are jaw openings.
function poseSample(pose,i){
  const sample={eyes:1,breath:0,gaze:0}
  if(pose==='talk'){
    const row=Math.floor(i/columns)
    sample.mouth=[0,.14,.29,.46,.64,.83,1][i%columns]
    sample.nod=[0,.036,.071,.112,.015,.019][row]
    sample.eyes=[1,1,1,1,.56,.018][row]
    sample.smile=.23
  } else if(i<=10) sample.breath=i/10
  else if(i<=14) sample.eyes=1-(i-10)/4
  else if(i<=24){
    const t=(i-14)/10
    sample.turn=.235*t
    sample.gaze=.05*Math.min(1,t*2.7)
    sample.tilt=-.039*t
  } else if(i<=32){
    const t=(i-24)/8
    sample.nod=.141*t
    sample.eyes=1-.18*t
    sample.smile=.15+.33*t
  } else {
    const t=(i-32)/9
    sample.tilt=.113*t
    sample.turn=-.062*t
    sample.smile=.15+.37*t
    sample.gaze=.009*t
  }
  return sample
}
async function render(look, pose, action) {
  let ms=0, update
  const actor = createGuide(canvas,{T,renderer,pixelRatio:()=>2,clock:()=>ms,
    hidden:()=>false,reducedMotion:{matches:false},nextFrame:f=>{update=f}})
  actor.setLook(look)
  actor.act(action)
  const sheet = Buffer.alloc(width*height*3*columns*rows)
  for(let i=0; i<columns*rows; i++){
    if(i===27)actor.act('rest')
    if(pose==='rest'||pose==='talk')actor.sample=poseSample(pose,i)
    update(ms+=1000/16)
    gl.readPixels(0,0,width*2,height*2,gl.RGBA,gl.UNSIGNED_BYTE,pixels)
    for(let j=0;j<pixels.length;j+=4){
      if(pixels[j+3]===0){
        const t=Math.max(0, Math.min(1,(1-Math.floor(j/(width*8))/(height*2))/.55))
        pixels[j]=185+67*t; pixels[j+1]=214+25*t; pixels[j+2]=216-4*t; pixels[j+3]=255
      }
    }
    const frame=await sharp(pixels,{raw:{width:width*2,height:height*2,channels:4}})
      .flip().resize(width,height).removeAlpha().raw().toBuffer()
    const stride=width*3
    for(let y=0;y<height;y++)frame.copy(sheet,
      ((Math.floor(i/columns)*height+y)*columns+i%columns)*stride,y*stride,(y+1)*stride)
  }
  const file=look+'_'+pose+'.webp'
  const result=await sharp(sheet,{raw:{width:width*columns,height:height*rows,channels:3}})
    .webp({quality:80,effort:5}).toFile(path.join(dir,file))
  console.log(file,result.size)
}
async function run(){
  fs.mkdirSync(dir,{recursive:true})
  for(const look of ['bob','bun']) for(const [pose,action] of Object.entries(actions))
    if(!process.argv[2] || process.argv.slice(2).includes(pose)) await render(look,pose,action)
}
run().catch(e=>{console.error(e);process.exitCode=1})
