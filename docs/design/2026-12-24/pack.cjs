// node pack.cjs with pngjs 7. Only runtime sprites go in assets.
const {PNG} = require('pngjs')
const fs = require('node:fs')
const path = require('node:path')
const read = name => PNG.sync.read(fs.readFileSync(path.join(__dirname,name+'.png')))
const b=read('xiaohe-b'), f=read('expressions')
const out=path.resolve(__dirname,'../../../apps/android/app/src/main/assets/tutor')
function sprite(name,src,x,y,width,height,edges=()=>[0,width],fade=0) {
  const dst=new PNG({width,height})
  PNG.bitblt(src,dst,x,y,width,height,0,0)
  for(let j=0;j<height;j++){
    const [left,right]=edges(j+y)
    for(let i=0;i<width;i++){
      const distance=Math.min(i-left,right-i,fade?Math.min(j,height-j):width)
      dst.data[(j*width+i)*4+3]=Math.round(255*Math.max(0,Math.min(1,distance/(fade||(j<height*.68?28:14)))))
    }
  }
  fs.writeFileSync(path.join(out,'b_'+name+'.png'), PNG.sync.write(dst))
}
sprite('front',f,444,5,442,740)
sprite('blink',f,134,297,226,91,undefined,10)
for(const [n,x] of [['closed',249],['open',1133],['round',1577]])
  sprite(n,f,x-59,406,118,78,undefined,10)
sprite('point',b,430,128,536,616,y=>[0,y<400?510:y<490?536:Math.max(435,536-(y-490)*1.35)])
sprite('listen',b,926,128,423,616,y=>[y<427?0:y<480?40:Math.max(0,40-(y-480)),423])
sprite('praise',b,1344,128,430,616)
