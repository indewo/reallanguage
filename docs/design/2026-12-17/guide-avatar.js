// Original articulated tutor. All geometry is local to the demo. No media capture.
function createGuide(canvas) {
  const T = window.THREE
  const scene = new T.Scene()
  const camera = new T.OrthographicCamera(-3, 3, 2.34, -2.34, .1, 30)
  camera.position.set(0, 0, 10)
  const renderer = new T.WebGLRenderer({canvas, alpha: true, antialias: true})
  renderer.setClearColor(0, 0)
  const {sin, cos, PI, max, min} = Math
  const vec = (x, y, z) => new T.Vector3(x, y, z)
  function material(color, options) {
    return new T.MeshStandardMaterial({color, roughness: .78, ...options})
  }
  const skin = material(0xffba8a)
  const ear = material(0xcf7658)
  const hair = material(0x35232a, {roughness:.55})
  const lock = material(0x43282b, {roughness:.56})
  const shine = material(0x623936)
  const brown = material(0x28131c)
  const jade = material(0x307465)
  const seam = material(0x20544c)
  const lapel = material(0x55927f)
  const cotton = material(0xfff0d4)
  const coral = material(0xe26a44)
  const brass = material(0xd69b46,{metalness:.32,roughness:.35})
  const rim = material(0x6d3930, {metalness:.15})
  const porcelain = material(0xfffaf1)
  const white = new T.MeshBasicMaterial({color:0xfff8ed})
  function add(parent, object, x=0, y=0, z=0) {
    object.position.set(x,y,z)
    parent.add(object)
    return object
  }
  const group = (p,...pos) => add(p, new T.Group(), ...pos)
  const mesh = (p,geo,mat,...pos) => add(p, new T.Mesh(geo,mat),...pos)
  const sphere = new T.SphereGeometry(1,32,22)
  function egg(p,mat,x,y,z,w,h,d,tilt=0) {
    const m=mesh(p,sphere,mat,x,y,z)
    m.scale.set(w,h,d)
    m.rotation.z=tilt
    return m
  }
  function arc(p,mat,r,points) {
    const curve=new T.CatmullRomCurve3(points.map(v=>vec(...v)))
    return mesh(p,new T.TubeGeometry(curve,24,r,8),mat)
  }
  // Vary both radii along each strand so the swept fringe tapers at the temples.
  function strand(p,mat,points) {
    const path=new T.CatmullRomCurve3(points.map(v=>vec(...v)))
    const a=[], indices=[]
    const n=32, sides=14
    for(let i=0;i<=n;i++){
      const t=i/n
      const o=path.getPoint(t), tangent=path.getTangent(t)
      const normal=vec(-tangent.y,tangent.x,0).normalize()
      const f=t*(points.length-1), j=min(Math.floor(f),points.length-2)
      const radius=k=>points[j][k]+(points[j+1][k]-points[j][k])*(f-j)
      for(let s=0;s<sides;s++){
        const angle=2*PI*s/sides
        const v=o.clone().addScaledVector(normal,cos(angle)*radius(3))
        a.push(v.x,v.y,v.z+sin(angle)*radius(4))
        if(!i)continue
        const k=i*sides+s, next=i*sides+(s+1)%sides
        indices.push(k-sides,next-sides,k, k,next-sides,next)
      }
    }
    const g=new T.BufferGeometry()
    g.setAttribute('position',new T.Float32BufferAttribute(a,3))
    g.setIndex(indices)
    g.computeVertexNormals()
    return mesh(p,g,mat)
  }
  scene.add(new T.HemisphereLight(0xfff7eb,0xffeadd,1.73))
  add(scene,new T.DirectionalLight(0xffead3,2.05),-5,7,5)
  add(scene,new T.DirectionalLight(0xd1ecff,.66),5,2,3)
  add(scene,new T.DirectionalLight(0xffe2af,3.4),-3,4,-4)
  // Cut-paper window. The far clouds and the sprig move at separate speeds.
  const flat=color=>new T.MeshBasicMaterial({color})
  function tile(x,y,z,w,h,color) {
    return mesh(scene,new T.PlaneGeometry(w,h),flat(color),x,y,z)
  }
  const sun=egg(scene,flat(0xffdc93),1.89,1.18,-3.81,.383,.383,.01)
  const cloud=group(scene,-1.91,.836,-3.7)
  for(const [x,y,r] of [[-.35,0,.29],[.05,.076,.41],[.38,.011,.24]]){
    egg(cloud,flat(0xfff9ec),x,y,0,r,r*.53,.015)
  }
  for(const [x,y,w,h,c,z] of [[-2.05,-.67,2.16,.792,0xb0cfc0,-3.61],
      [2.63,-.627,2.754,.962,0xbdd2bc,-3.56],[-.8,-1.18,2.81,.947,0x94baa5,-3.51],
      [2.42,-1.13,2.22,1.047,0x94b5a3,-3.47]]){
    egg(scene,flat(c),x,y,z,w,h,.014)
  }
  for(const s of [-1,1]){
    tile(1.514*s,.1,-3.33,.087,5,0xfff6df)
    tile(1.562*s,.1,-3.32,.019,5,0xe2d5b6)
  }
  tile(0,.456,-3.3,12,.084,0xfff9e9)
  tile(0,-1.236,-3.29,12,.16,0xfff5db)
  tile(0,-1.832,-3.29,12,1.078,0xd0a581)
  const sprig=group(scene,-2.419,-1.81,-2.66)
  const stem=material(0x526e44)
  arc(sprig,stem,.015,[[0,0,0],[.098,.726,0],[-.074,1.449,0]])
  for(const [x,y,a,c] of [[-.163,1.407,.414,0x6f9562],[.24,1.19,-.77,0x97af68],
     [-.133,.956,.951,0x4c8061],[.304,.781,-.819,0x668452],[-.149,.562,1.144,0x88a365]]){
    egg(sprig,material(c),x,y,.012,.129,.334,.077,a)
  }
  mesh(scene,new T.CylinderGeometry(.34,.247,.697,28),coral,-2.421,-1.84,-2.656)
  mesh(scene,new T.CylinderGeometry(.364,.363,.096,28),cotton,-2.421,-1.482,-2.656)
  for(const [i,color] of [0x305865,0x995933,0x608d80].entries()){
    const book=group(scene,2.254+.12*(i%2),-2.03+i*.214,-2.655)
    for(const s of [-1,1]){
      mesh(book,new T.BoxGeometry(1.5,.046,.728),material(color),0,s*.082,0)
    }
    mesh(book,new T.BoxGeometry(1.423,.131,.701),cotton,.005,0,0)
    mesh(book,new T.BoxGeometry(.104,.197,.731),material(color),-.685,0,0)
  }
  const body=group(scene,-.14,-1.65,0)
  const head=group(body,0,1.814,0)
  const fringe=group(head)
  // Head with a tapered jaw and painted-in blush, shadows and warm temples.
  const g=new T.SphereGeometry(1,96,72)
  const pos=g.getAttribute('position'), colors=[]
  for(let i=0;i<pos.count;i++){
    const y=pos.getY(i),x=pos.getX(i)*(.999+.102*min(0,y)),z=pos.getZ(i)*.93
    pos.setXYZ(i,x,y*1.103,z)
    const pink=Math.exp(-((Math.abs(x)-.565)**2/.048+(y+.28)**2/.024))*max(z,0)
    const tone=new T.Color(0xffc29a).lerp(new T.Color(0xec6c62),pink*1.06)
    tone.multiplyScalar(1-.26*max(y,0)-.28*max(-y-.6,0)-.09*x*x)
    colors.push(tone.r,tone.g,tone.b)
  }
  g.setAttribute('color',new T.Float32BufferAttribute(colors,3))
  g.computeVertexNormals()
  mesh(head,g,material(0xffffff,{vertexColors:true}))
  egg(head,hair,0,.07,-.41,1.135,1.22,.99)
  egg(head,hair,0,.62,-.24,1.093,.817,1.026)
  egg(fringe,coral,-.58,1.049,-.35,.54,.26,.5,.45)
  egg(fringe,lock,-.71,1.327,-.39,.538,.473,.54,.55)
  egg(fringe,hair,-.875,1.32,-.15,.36,.409,.33,-.48)
  arc(fringe,shine,.021,[[-1.1,1.39,.036],[-.92,1.622,.089],[-.66,1.675,.042]])
  for(const s of [-1,1]){
    egg(head,hair,s*.88,.02,-.235,.285,.929,.452,-s*.105)
    egg(head,skin,s*.961,-.256,.041,.162,.235,.156,s*-.25)
    egg(head,ear,s*1.018,-.26,.175,.079,.129,.025)
    egg(head,brass,s*.999,-.414,.145,.068,.065,.079)
    egg(head,porcelain,s*.999,-.488,.166,.078,.098,.072)
    strand(fringe,hair,[[s*.85,.65,.34,.12,.10],[s*.932,.28,.33,.145,.14],
      [s*.958,-.105,.26,.068,.083],[s*.907,-.39,.22,.002,.002]])
  }
  strand(fringe,lock,[[.39,.915,.4,.05,.05],[.084,1.032,.615,.325,.287],
    [-.35,.86,.729,.327,.28],[-.761,.574,.568,.245,.257],[-.966,.24,.34,.12,.136],[-.94,-.14,.306,.002,.002]])
  strand(fringe,hair,[[.44,.986,.52,.05,.06],[.104,.901,.803,.178,.18],
    [-.23,.692,.905,.144,.15],[-.612,.532,.769,.092,.098],[-.865,.298,.499,.001,.001]])
  strand(fringe,lock,[[.046,1.1,.351,.05,.07],[.468,.993,.592,.294,.26],
    [.74,.687,.604,.242,.24],[.952,.327,.373,.174,.163],[.94,-.12,.331,.002,.003]])
  strand(fringe,shine,[[-.63,.822,.949,.001,.001],[-.46,.986,.981,.026,.016],
    [-.287,1.074,.981,.023,.018],[-.084,1.137,.908,.001,.001]])
  strand(fringe,hair,[[.387,.825,.78,.004,.004],[.519,.666,.775,.047,.048],[.727,.475,.645,.001,.001]])
  // Twin round frames, a curved bridge and individual eyelid, pupil and brow controls.
  const eyes=[]
  const iris = material(0x924b2c)
  for(const s of [-1,1]){
    const socket=group(head,.404*s,-.061,.829)
    socket.rotation.y=s*.325
    const lid=group(socket), gaze=group(lid), brow=group(socket,0,.371,-.048)
    egg(lid,porcelain,0,0,0,.228,.202,.081)
    egg(gaze,brown,0,0,.061,.141,.162,.045)
    egg(gaze,iris,0,-.02,.086,.12,.145,.028)
    egg(gaze,brown,0,.028,.105,.091,.124,.017)
    egg(gaze,white,-.058,.083,.122,.044,.046,.011)
    egg(gaze,white,.06,-.041,.119,.019,.019,.008)
    arc(lid,brown,.023,[[-s*.208,0,.031],[-s*.105,.17,.066],[s*.055,.197,.072],[s*.201,.123,.052],[s*.255,.135,.02]])
    arc(brow,lock,.038,[[-s*.18,-.006,0],[-s*.038,.06,0],[s*.08,.066,0],[s*.172,.018,-.028]])
    const lens=group(head,s*.404,-.04,.981)
    lens.rotation.y=s*.23
    mesh(lens,new T.TorusGeometry(.35,.029,10,64),rim)
    arc(lens,brass,.014,[[-.35,0,.014],[-.25,-.247,.014],[0,-.352,.014],[.25,-.247,.014],[.35,0,.014]])
    egg(lens,brass,s*.357,.046,0,.049,.041,.043)
    arc(head,rim,.026,[[s*.767,0,.895],[s*.896,.021,.68],[s*1.01,-.062,.112]])
    eyes.push({lid,gaze,brow,s})
  }
  arc(head,rim,.03,[[-.091,-.034,1.049],[0,.012,1.068],[.091,-.034,1.049]])
  egg(head,skin,0,-.273,.898,.108,.109,.129)
  // Shape the lips from the two corners inward. Keep the teeth behind the upper lip.
  const mouth=group(head,0,-.564,.806)
  mouth.rotation.x=.495
  function band(mat) {
    const geo=new T.PlaneGeometry(1,1,24,1)
    mesh(mouth,geo,mat)
    return geo.getAttribute('position')
  }
  const cavity=band(flat(0x712e33)), teeth=band(flat(0xfffaeb)), tongue=band(flat(0xe9786c))
  function say(amount,smile) {
    const width=.216+.051*smile-.039*amount
    for(let i=0;i<=24;i++){
      const u=i/12-1,f=1-u*u,x=width*u,z=-.028*u*u
      const top=(.044+.03*smile)*u*u+.046*amount*f
      const bottom=top-(.037+.08*smile+.168*amount)*f
      cavity.setXYZ(i,x,top,z)
      cavity.setXYZ(i+25,x,bottom,z)
      teeth.setXYZ(i,x,top-.008*f,z+.002)
      teeth.setXYZ(i+25,x,top-(.008+.037*smile+.042*amount)*f,z+.002)
      tongue.setXYZ(i,x,bottom+.047*amount*f*f,z+.003)
      tongue.setXYZ(i+25,x,bottom,z+.003)
    }
    cavity.needsUpdate=teeth.needsUpdate=tongue.needsUpdate=true
  }
  say(0,.4)
  // Blouse, notched cardigan, silk neck scarf and enamel brooch.
  egg(body,material(0xe09773),0,.85,-.08,.322,.611,.343)
  egg(body,jade,0,-.688,-.077,1.32,1.252,.697)
  egg(body,cotton,0,-.392,.302,.647,.924,.387)
  for(const s of [-1,1]){
    egg(body,jade,.91*s,-.657,-.004,.468,1.096,.574,s*.335)
    egg(body,lapel,s*.528,-.161,.527,.225,.738,.114,-s*.485)
    egg(body,cotton,s*.301,.252,.533,.255,.369,.133,s*-.516)
    arc(body,seam,.014,[[s*.792,.466,.437],[s*.659,.037,.63],[s*.238,-.73,.649]])
  }
  egg(body,jade,0,-.08,-.125,1.303,.638,.513)
  for(const s of [-1,1]){
    egg(body,jade,.905*s,-.075,.015,.545,.479,.464,-s*.554)
    egg(body,lapel,s*.807,-.054,.488,.225,.505,.082,-s*1.062)
    egg(body,brass,.969*s,-.093,.577,.043,.043,.02)
  }
  const scarf=group(body,0,.17,.739)
  egg(scarf,coral,.117,-.236,0,.127,.355,.07,.446)
  egg(scarf,coral,-.13,-.165,0,.118,.27,.054,-.548)
  egg(scarf,coral,0,.021,.06,.188,.156,.093)
  egg(scarf,brass,0,.021,.146,.074,.074,.028)
  const yAxis=vec(0,1,0)
  const upperLength=1.51, lowerLength=1.36
  const axis=vec(), pole=vec(), limbAxis=vec()
  function limb(m,a,b,r){
    m.position.lerpVectors(a,b,.5)
    limbAxis.subVectors(b,a)
    m.scale.set(r,limbAxis.length()*.5+r*.73,r)
    m.quaternion.setFromUnitVectors(yAxis,limbAxis.normalize())
  }
  // Constrain the elbow to the intersection of the upper and lower arm spheres.
  // The outward pole keeps it on the same side as the wrist passes the shoulder.
  function solveArm(shoulder,elbow,wrist,outward){
    axis.subVectors(wrist,shoulder)
    const d=T.MathUtils.clamp(axis.length(),upperLength-lowerLength+.001,upperLength+lowerLength-.001)
    axis.normalize()
    wrist.copy(shoulder).addScaledVector(axis,d)
    const along=(upperLength**2-lowerLength**2+d*d)/(2*d)
    pole.set(outward,-1,.315)
    pole.addScaledVector(axis,-pole.dot(axis)).normalize()
    elbow.copy(shoulder).addScaledVector(axis,along)
      .addScaledVector(pole,Math.sqrt(max(0,upperLength**2-along**2)))
  }
  function arm(s){
    const upper=egg(body,jade,0,0,0,1,1,1)
    const lower=egg(body,jade,0,0,0,1,1,1)
    const cuff=egg(body,lapel,0,0,0,1,1,1)
    const hand=group(body)
    egg(hand,skin,0,.183,0,.239,.302,.134)
    const fingers=[]
    for(let i=0;i<4;i++){
      const root=group(hand,(i-1.5)*s*.111,.335,0)
      const h=[.373,.418,.359,.272][i]
      egg(root,skin,0,h*.42,0,.073,h*.643,.077)
      fingers.push(root)
    }
    const thumb=group(hand,-s*.154,.126,.044)
    egg(thumb,skin,0,.16,0,.091,.218,.096)
    return {upper,lower,cuff,hand,fingers,thumb,s,shoulder:vec(s*1.037,-.012,.01),elbow:vec(),wrist:vec(),seamTop:vec()}
  }
  const arms=[arm(-1),arm(1)]
  const api={level:0,speaking:false,listening:false,frame:0,act}
  const calm=matchMedia('(prefers-reduced-motion: reduce)')
  let cue='intro',start=0,last=0,open=0,width=0,height=0
  const weights={point:0,wave:0,ear:0,approve:0,palm:0}
  const intentions={...weights}
  function act(value){
    cue=value
    start=performance.now()/1000
  }
  function animate(ms){
    requestAnimationFrame(animate)
    const w=canvas.clientWidth,h=canvas.clientHeight
    if(!w||!h||document.hidden||ms-last*1000<16)return
    const t=ms/1000,dt=min(.09,t-last),age=max(0,t-start)
    last=t
    if(width!==w||height!==h){
      width=w;height=h
      renderer.setPixelRatio(min(2,devicePixelRatio))
      renderer.setSize(w,h,false)
      camera.top=max(2.34,2.634*h/w)
      camera.bottom=2.34-2*camera.top
      camera.top=2.34
      camera.right=(camera.top-camera.bottom)*w/(2*h)
      camera.left=-camera.right
      camera.updateProjectionMatrix()
    }
    const ease=(a,b,r)=>a+(b-a)*(1-Math.exp(-dt*r))
    const waveHello=cue==='intro'||cue==='partial'
    const pleased=['right','yes','done'].includes(cue)
    const retry=cue==='hint'||cue==='wrong'
    const listen=api.listening||(!api.speaking&&['listen','say','scene'].includes(cue))
    const phase=calm.matches?0:age
    const settled=phase>4.95&&!api.listening
    let target
    if(settled)target='rest'
    else if(listen)target='ear'
    else if(pleased)target=phase<3.45?'approve':'palm'
    else if(waveHello&&age<2.25)target='wave'
    else if(retry||phase>3.44)target='palm'
    else target='point'
    for(const k in weights){
      // Ease both ends of the reach, including when an answer interrupts a cue.
      intentions[k]=ease(intentions[k],k===target?1:0,11)
      weights[k]=ease(weights[k],intentions[k],11)
    }
    const {point,wave,ear:hear,approve,palm}=weights
    const active=calm.matches?0:1
    const pulse=sin(2.76*t)*active
    const nod=sin(age*7.5)*Math.exp(-age*.81)*active
    const focus=point*.303+hear*.14+palm*.124
    body.position.y=-1.65+.032*pulse+.055*approve*nod
    body.position.x=-.14+.06*wave-.112*hear+.098*point
    body.rotation.z=.025*wave+.039*hear-.041*point+.008*pulse
    body.rotation.y=.14*point-.094*hear+.042*pulse
    head.rotation.y=focus+.017*pulse+(retry?.21*nod:0)
    head.rotation.x=-.052+.071*hear+.019*pulse+(pleased?.21*nod:0)
    head.rotation.z=wave*.094+hear*.162-.135*palm+.031*pulse-.048*approve
    fringe.rotation.z=.02*pulse+.047*nod
    scarf.rotation.z=.034*pulse-.065*nod
    const blink=min(1,Math.abs(t%3.83-1.54)*8.8,Math.abs(t%7.66-2.07)*11.3)
    for(const {lid,gaze,brow,s} of eyes){
      lid.scale.y=.045+.952*blink*(1-.15*approve)
      gaze.position.x=.02*point+.011*hear+.009*sin(t*1.96)*active
      gaze.position.y=-.015+.015*pulse
      brow.position.y=.375+.052*hear+.03*wave+.034*approve
      brow.rotation.z=(retry?-.19*s:0)+s*.07*pulse
    }
    open=ease(open,api.level,27)
    say(open,.059+.27*wave+.78*approve+.117*palm)
    cloud.position.x=-1.91+.35*sin(t*.311)*active
    sprig.rotation.z=.047*sin(t*1.88)*active
    sun.scale.setScalar(.373+.011*pulse)
    for(const {upper,lower,cuff,hand,fingers,thumb,s,shoulder,elbow,wrist,seamTop} of arms){
      const right=s>0, greet=right?wave:0, lift=right?point+palm:0
      const ok=right?approve:0, cup=right?0:hear
      const down=max(0,1-greet-lift-ok-cup)
      const bend=4*down*(1-down)
      const sweep=sin(6.1*age)*active
      wrist.set(s*(down*1.31+greet*(1.78-.09*sweep)+lift*1.947+ok*1.27+cup*1.36+.45*bend),
        -2.695*down+1.146*greet+lift*.55+.742*ok+.858*cup+.032*pulse,
        .49*down+1.62*greet+1.43*lift+1.54*ok+1.37*cup+.83*bend)
      solveArm(shoulder,elbow,wrist,s*(.86*down+.2*greet+.38*lift+.185*ok+.43*cup))
      limb(upper,shoulder,elbow,.354)
      limb(lower,elbow,wrist,.266)
      seamTop.lerpVectors(wrist,elbow,.15)
      limb(cuff,seamTop,wrist,.224)
      hand.position.copy(wrist)
      hand.position.y+=.076
      hand.rotation.z=greet*(-.21+.255*sweep)-lift*1.206-ok*1.19-cup*.015-down*1.37*s
      hand.rotation.y=-s*(.13*greet+.61*lift+.304*cup+.48*ok)
      hand.rotation.x=-.47*lift-.112*greet+.28*cup+.275*ok
      const curl=(right?point:0)
      fingers.forEach((finger,i)=>{
        finger.rotation.z=(1.5-i)*s*(.16*greet+.066*lift+.083*cup)
        finger.rotation.x=ok*1.84+(i?curl*1.845:0)+cup*.315
      })
      thumb.rotation.z=s*(.861*greet+.816*cup+.484*lift+1.104*ok)
      thumb.rotation.x=lift*.842
    }
    renderer.render(scene,camera)
    api.frame++
  }
  act('intro')
  requestAnimationFrame(animate)
  return api
}
