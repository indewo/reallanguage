// Original articulated tutor. All geometry is local to the demo. No media capture.
function createGuide(canvas, {
  T = window.THREE,
  renderer = new T.WebGLRenderer({canvas, alpha:true, antialias:true}),
  reducedMotion = matchMedia('(prefers-reduced-motion: reduce)'),
  pixelRatio = () => devicePixelRatio,
  hidden = () => document.hidden,
  clock = () => performance.now(),
  nextFrame = requestAnimationFrame,
} = {}) {
  const scene = new T.Scene()
  const camera = new T.OrthographicCamera(-3, 3, 2.34, -2.34, .1, 30)
  camera.position.set(0, 0, 10)
  renderer.setClearColor(0, 0)
  const {sin, cos, PI, max, min} = Math
  const vec = (x, y, z) => new T.Vector3(x, y, z)
  function material(color, options) {
    return new T.MeshStandardMaterial({color, roughness: .78, ...options})
  }
  const skin = material(0xffc49e)
  const ear = material(0xcf7658)
  const hair = material(0x36212a, {roughness:.55})
  const lock = material(0x4d2f2d, {roughness:.56})
  const jade = material(0x366a60)
  const seam = material(0x20544c)
  const lapel = material(0x508573)
  const cotton = material(0xfff0d4)
  const coral = material(0xe26a44)
  const brass = material(0xc58843,{metalness:.32,roughness:.35})
  const rim = material(0x71382c, {metalness:.15})
  const porcelain = material(0xfffaf1)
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
    const n=36, sides=18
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
  scene.add(new T.HemisphereLight(0xfff7eb,0xffe4da,2.015))
  add(scene,new T.DirectionalLight(0xfff3e8,1.85),-5,7,5)
  add(scene,new T.DirectionalLight(0xe1f2ff,.85),5,2,3)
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
  const head=group(body,0,1.762,0)
  head.scale.setScalar(1.086)
  const fringe=group(head)
  // A softly tapered cheek and chin. Use the same profile for the face,
  // eyelids and lips so that expressions stay on the skin in three-quarter view.
  const {exp,sqrt,abs,pow}=Math
  const gauss=(x,y,xx,yy)=>exp(-(x*x/xx+y*y/yy))
  function widthAt(y) {
    return .96 + .02*gauss(0,y+.34,1,.059) - .175*max(-y-.35,0)
  }
  function relief(x,y) {
    return .12*gauss(x,y+.282,.009,.0056)+.088*gauss(x,y+.136,.005,.039)
      +.043*gauss(abs(x)-.493,y+.333,.066,.032)
      -.049*gauss(abs(x)-.39,y+.042,.071,.034)
      +.038*gauss(x,y+.525,.071,.018)
  }
  function skinZ(x,y){
    const v=y/(y<0 ? .989 : 1.124)
    return .912*sqrt(max(0,1-v*v-(x/widthAt(y))**2))+relief(x,y)
  }
  const face=new T.SphereGeometry(1,148,104)
  const pos=face.getAttribute('position'), colors=[]
  for(let i=0;i<pos.count;i++){
    const v=pos.getY(i), y=v*(v<0 ? .989 : 1.124),x=pos.getX(i)*widthAt(y)
    const z=pos.getZ(i), f=max(0,z)
    pos.setXYZ(i,x,y,z>0?skinZ(x,y):z*.912)
    const cheek=gauss(abs(x)-.548,y+.337,.054,.02)
    const flush=.82*cheek+.38*gauss(x,y+.28,.019,.009)
    const socket=gauss(abs(x)-.422,y-.079,.077,.038)
    const shadow=.28*max(y,0)+.18*socket+.08*x*x+.27*max(0,-y-.7)
    const tone=new T.Color(0xffd1b1).lerp(new T.Color(0xed716d),flush*f)
    tone.multiplyScalar(1-shadow)
    colors.push(tone.r,tone.g,tone.b)
  }
  face.setAttribute('color',new T.Float32BufferAttribute(colors,3))
  face.computeVertexNormals()
  mesh(head,face,material(0xffffff,{vertexColors:true,roughness:.94}))
  const fleck=material(0xdb8664)
  for(const s of [-1,1]){
    for(const [x,y,r] of [[.512,-.299,.014],[.618,-.277,.012],[.547,-.347,.01]]){
      egg(head,fleck,x*s,y,skinZ(x,y),r,r,r*.85)
    }
    egg(head,material(0xdd8769),s*.056,-.321,skinZ(.056,-.321),.02,.01,.012)
    egg(head,skin,s*.933,-.239,.09,.16,.201,.159,-s*.22)
    egg(head,ear,s*.989,-.244,.234,.078,.114,.022)
    egg(head,brass,s*.982,-.395,.217,.082,.083,.06)
    egg(head,porcelain,s*.982,-.393,.255,.061,.061,.049)
  }
  // Chestnut hair gathered behind the crown. Tapered ribbons carry the
  // highlights along the part and down the sides, away from the eyes.
  const umber=material(0x744339,{roughness:.92})
  const honey=material(0xa35f3d,{roughness:.94})
  egg(head,hair,0,.032,-.461,1.139,1.239,1.004)
  egg(head,hair,0,.565,-.297,1.114,.817,1.021)
  // The hairline meets the forehead in a soft arc under the part.
  strand(fringe,hair,[[.13,.842,.543,.008,.006],[.193,.736,.689,.072,.087],
    [.323,.633,.715,.086,.072],[.569,.533,.584,.073,.063],[.738,.448,.456,.002,.002]])
  const updo=group(head)
  egg(updo,lock,-.56,1.248,-.409,.648,.452,.526,.2)
  strand(updo,hair,[[-1.05,1.03,-.21,.01,.02],[-1.074,1.408,-.164,.134,.167],
    [-.763,1.637,-.16,.134,.133],[-.225,1.54,-.16,.08,.1],[0,1.219,-.309,.01,.012]])
  strand(updo,umber,[[-1.138,1.294,-.038,.001,.001],[-.911,1.56,.005,.03,.021],
    [-.628,1.632,.008,.016,.009],[-.435,1.625,-.005,.001,.001]])
  // Tie and a pair of fabric loops.
  const knot=group(updo,-.989,1.016,.231)
  knot.rotation.z=.72
  egg(knot,coral,-.14,.14,-.04,.212,.119,.098,-.46)
  egg(knot,coral,.157,.138,-.038,.206,.119,.092,.55)
  egg(knot,brass,0,.036,.045,.079,.08,.07)
  for(const s of [-1,1]){
    egg(head,hair,s*.904,-.018,-.335,.29,.94,.498,-s*.136)
    strand(fringe,hair,[[s*.811,.754,.339,.08,.1],[s*.961,.474,.32,.18,.191],
      [s*.898,.076,.409,.102,.113],[s*.87,-.223,.374,.042,.072],[s*.926,-.387,.31,.002,.002]])
    strand(fringe,umber,[[s*.988,.574,.427,.002,.002],[s*.987,.218,.508,.019,.017],
      [s*.911,-.061,.499,.012,.01],[s*.886,-.245,.445,.002,.002]])
    strand(fringe,lock,[[s*.97,-.23,-.001,.04,.09],[s*1.092,-.625,.01,.072,.109],
      [s*.992,-.882,.127,.027,.045],[s*.941,-.998,.16,.003,.003]])
  }
  strand(fringe,lock,[[.376,.963,.39,.06,.12],[.051,1.092,.518,.279,.284],
    [-.462,.931,.577,.358,.337],[-.877,.616,.452,.262,.279],
    [-.998,.241,.362,.121,.112],[-.948,-.065,.304,.002,.003]])
  strand(fringe,hair,[[.374,1.047,.517,.003,.002],[.29,.999,.679,.116,.136],[.074,.899,.784,.236,.209],
    [-.288,.66,.804,.196,.196],[-.641,.468,.668,.15,.169],[-.813,.232,.505,.074,.078],[-.889,-.092,.429,.004,.006]])
  strand(fringe,lock,[[.17,1.084,.401,.097,.134],[.494,1.002,.566,.301,.265],
    [.764,.711,.581,.229,.244],[.922,.422,.416,.166,.176],[.952,-.147,.321,.003,.004]])
  strand(fringe,hair,[[.16,1.106,.558,.001,.001],[.283,.88,.733,.157,.144],[.43,.74,.71,.144,.163],
    [.712,.521,.604,.126,.128],[.87,.17,.462,.017,.03],[.874,.063,.414,.003,.002]])
  strand(fringe,umber,[[.17,1.062,.857,.002,.002],[-.18,.873,.982,.032,.015],
    [-.469,.686,.911,.039,.031],[-.722,.538,.741,.002,.002]])
  strand(fringe,honey,[[.119,1.041,.944,.001,.001],[-.005,.964,1.002,.011,.009],
    [-.182,.87,1.008,.002,.002]])
  strand(fringe,umber,[[-.121,1.243,.746,.001,.002],[-.452,1.137,.851,.034,.021],
    [-.744,.925,.78,.024,.02],[-.931,.734,.696,.002,.002]])
  strand(fringe,umber,[[.429,1.128,.787,.002,.002],[.62,.978,.843,.031,.026],
    [.849,.721,.795,.019,.019],[.971,.481,.599,.001,.002]])
  strand(fringe,lock,[[-.045,.697,.876,.009,.013],[-.314,.491,.856,.031,.037],
    [-.637,.392,.714,.022,.029],[-.797,.189,.576,.002,.004]])
  strand(fringe,lock,[[-.68,1.102,.298,.005,.004],[-.465,1.251,.44,.041,.057],
    [-.182,1.398,.316,.015,.027],[.028,1.437,.237,.001,.001]])
  strand(fringe,hair,[[.29,1.156,.359,.003,.003],[.583,1.231,.382,.023,.041],
    [.836,1.146,.268,.014,.017],[.982,.984,.191,.001,.001]])
  // Each iris is painted on a curved opening. The eyelids slide over it
  // instead of squashing the pupil when she blinks or smiles.
  const eyes=[]
  function panel(parent,mat,cols,rows=1) {
    const geo=new T.PlaneGeometry(1,1,cols,rows)
    const m=mesh(parent,geo,mat)
    m.frustumCulled=false
    return geo.getAttribute('position')
  }
  const lashInk=flat(0x43232a)
  for(const s of [-1,1]){
    const iris=new T.ShaderMaterial({
      uniforms:{look:{value:new T.Vector2()}},
      vertexShader:`varying vec2 px;
        void main(){
          px=position.xy;
          gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.);
        }`,
      fragmentShader:`varying vec2 px;
        uniform vec2 look;
        void main(){
          vec2 p=(px-look)/vec2(.132,.149);
          float d=length(p);
          vec3 color=mix(vec3(.048,.012,.009),vec3(.48,.179,.061),smoothstep(-.37,.94,-p.y));
          color=mix(color,vec3(.029,.011,.011),smoothstep(.8,.98,d));
          color=mix(vec3(.016,.006,.008),color,smoothstep(.54,.61,length(p-vec2(0.,.108))));
          vec3 sclera=vec3(1.,.932,.828)*(.98-.2*smoothstep(.25,.84,p.y));
          color=mix(color,sclera,smoothstep(.96,1.035,d));
          color=mix(color,vec3(1.,.99,.959),1.-smoothstep(.192,.242,length(p-vec2(-.32,.336))));
          color=mix(color,vec3(1.,.8,.597),1.-smoothstep(.067,.12,length(p-vec2(.372,-.388))));
          gl_FragColor=vec4(color,1.);
          #include <colorspace_fragment>
        }`
    })
    const eye=panel(head,iris,30,7),lash=panel(head,lashInk,30)
    strand(head,lashInk,[[s*.568,-.026,skinZ(.568,-.026)+.014,.003,.004],
      [s*.616,-.047,skinZ(.616,-.047)+.021,.012,.019],
      [s*.665,-.006,skinZ(.665,-.006)+.009,.001,.002]])
    const brow=group(head,s*.394,.261,.802)
    strand(brow,hair,[[-s*.182,-.015,.085,.004,.004],[-s*.092,.019,.06,.035,.022],
      [s*.047,.042,.005,.029,.02],[s*.153,.034,-.048,.018,.016],[s*.232,-.017,-.099,.001,.001]])
    function draw(lift,joy,dx,dy) {
      iris.visible=lift>.07
      iris.uniforms.look.value.set(s*.394+dx,-.066+dy)
      for(let i=0;i<=30;i++){
        const u=i/15-1,f=pow(max(0,1-u*u),.75)
        const x=.408*s+u*.221
        const center=-.091+.017*u*s+.018*joy
        const lid=center+f*(.039+.116*lift)
        const waterline=center+f*(.036-(.153-.026*joy)*lift)
        for(let j=0;j<=7;j++){
          const v=j/7,y=lid+(waterline-lid)*v
          eye.setXYZ(j*31+i,x,y,skinZ(x,y)+.009+.042*f*v*(1-v))
        }
        const thickness=.013+.033*f+.012*u*s
        lash.setXYZ(i,x,lid+thickness*.58,skinZ(x,lid+thickness*.58)+.015)
        lash.setXYZ(i+31,x,lid-thickness*.42,skinZ(x,lid-thickness*.42)+.015)
      }
      eye.needsUpdate=lash.needsUpdate=true
    }
    eyes.push({brow,s,draw})
  }
  // Looser, shoulder-length version. Separate hair, same head and rig.
  const bob=group(head)
  const barrette=group(fringe,.861,.54,.752)
  for(const side of [-1,1]){
    const wave=group(bob)
    wave.scale.x=side
    egg(wave,hair,.716,-.489,-.457,.525,.855,.529,-.183)
    strand(wave,lock,[[.868,.819,-.043,.113,.17],[1.04,.327,-.056,.176,.253],
      [1.029,-.198,-.021,.149,.21],[1.157,-.732,-.091,.17,.263],
      [.959,-1.148,.032,.181,.283],[.655,-1.192,.247,.046,.091],[.572,-1.043,.319,.003,.003]])
    strand(wave,hair,[[1.067,.092,.014,.057,.075],[1.137,-.423,.032,.086,.131],
      [1.258,-.747,.093,.099,.13],[1.205,-1.024,.173,.058,.089],[1.028,-1.12,.204,.002,.003]])
    strand(wave,umber,[[1.023,-.398,.182,.002,.002],[1.091,-.759,.223,.029,.036],
      [1.029,-.952,.266,.018,.027],[.867,-1.096,.341,.003,.003]])
  }
  // A pair of brass leaves, echoing the little wheat pin on the cardigan.
  arc(barrette,brass,.015,[[-.096,-.128,.049],[0,0,.079],[.072,.136,.077]])
  egg(barrette,brass,-.038,.04,.089,.043,.091,.022,.529)
  egg(barrette,brass,.061,.103,.083,.04,.09,.022,-.386)
  egg(barrette,brass,.042,-.016,.084,.04,.102,.024,-1.025)
  egg(barrette,porcelain,-.073,-.097,.072,.038,.038,.031)
  // Thin tortoiseshell upper rims and gold wire underneath.
  const glasses=group(head)
  for(const s of [-1,1]){
    const lens=group(glasses,s*.419,-.11,.987)
    lens.rotation.y=s*.277
    const edge=t=>[.356*cos(t)*(1+.085*sin(t)),.29*sin(t)+s*.023*cos(t),0]
    for(const [offset,m,r] of [[0,rim,.021],[PI,brass,.013]]){
      arc(lens,m,r,Array.from({length:19},(_,i)=>edge(offset+i*PI/18)))
    }
    egg(lens,brass,s*.352,.018,0,.041,.027,.021)
    arc(glasses,rim,.019,[[s*.767,-.059,.922],[s*.9,-.014,.602],[s*1.008,-.094,.107]])
  }
  arc(glasses,brass,.022,[[-.096,-.076,1.09],[0,-.042,1.112],[.096,-.076,1.09]])
  // Form the smile and lip color directly on the jaw profile.
  const lips=panel(head,flat(0xc75d54),32), cavity=panel(head,flat(0x6f2832),32)
  const teeth=panel(head,flat(0xfff6e8),32),tongue=panel(head,flat(0xe87770),32)
  function lipRow(attr,i,x,upper,lower,offset) {
    attr.setXYZ(i,x,upper,skinZ(x,upper)+offset)
    attr.setXYZ(i+33,x,lower,skinZ(x,lower)+offset)
  }
  function say(amount,smile) {
    const w=.187+.064*smile-.017*amount
    for(let i=0;i<=32;i++){
      const u=i/16-1,f=1-u*u,x=w*u
      const y=-.488+(.036+.041*smile)*u*u
      const top=y+.04*amount*f,bottom=y-(.021+.066*smile+.122*amount)*f
      const grin=Math.max(0,smile-.46)

      lipRow(lips,i,x,top+.018*f,bottom-.025*f,.018)
      lipRow(cavity,i,x,top,bottom,.027)
      lipRow(teeth,i,x,top-.003*f,top-(.003+.079*grin+.055*amount)*f,.03)
      lipRow(tongue,i,x,bottom+.052*amount*f*f,bottom,.03)
    }
    lips.needsUpdate=cavity.needsUpdate=teeth.needsUpdate=tongue.needsUpdate=true
  }
  // Blouse, notched cardigan, silk neck scarf and enamel brooch.
  mesh(body,new T.CylinderGeometry(.233,.268,.761,48),material(0xe09a79),0,.675,-.033)
  egg(body,jade,0,-.688,-.077,1.32,1.252,.697)
  egg(body,cotton,0,-.392,.302,.647,.924,.387)
  for(const s of [-1,1]){
    egg(body,jade,.91*s,-.657,-.004,.468,1.096,.574,s*.335)
    egg(body,lapel,s*.528,-.161,.527,.193,.727,.104,-s*.485)
    strand(body,cotton,[[s*.081,.135,.592,.008,.012],[s*.182,.253,.576,.121,.105],
      [s*.359,.353,.478,.164,.102],[s*.449,.459,.34,.067,.052],[s*.45,.509,.247,.006,.009]])
    arc(body,seam,.014,[[s*.792,.466,.437],[s*.659,.037,.63],[s*.238,-.73,.649]])
  }
  egg(body,jade,0,-.08,-.125,1.303,.638,.513)
  for(const s of [-1,1]){
    egg(body,jade,.905*s,-.075,.015,.545,.479,.464,-s*.554)
    strand(body,lapel,[[s*.557,.502,.328,.005,.004],[s*.676,.225,.487,.176,.079],
      [s*.818,.055,.482,.199,.088],[s*.994,-.091,.469,.089,.043],[s*1.091,-.144,.451,.005,.004]])
  }
  const scarf=group(body,0,.167,.739)
  scarf.scale.set(.752,.774,.756)
  strand(scarf,coral,[[0,-.015,0,.062,.051],[.145,-.296,.014,.142,.083],[.274,-.474,.013,.121,.057],[.311,-.587,.003,.004,.004]])
  strand(scarf,coral,[[-.025,.012,-.01,.055,.057],[-.162,-.21,0,.13,.05],[-.3,-.288,.001,.077,.05],[-.36,-.369,0,.004,.007]])
  egg(scarf,coral,0,.021,.06,.188,.156,.093)
  egg(scarf,brass,0,.021,.146,.074,.074,.028)
  const pin=group(body,-.736,-.042,.629)
  arc(pin,brass,.013,[[-.069,-.128,.009],[0,.006,.027],[.02,.119,.012]])
  egg(pin,brass,-.057,.003,.001,.034,.093,.018,.632)
  egg(pin,brass,.033,.102,.001,.033,.094,.018,-.32)
  egg(pin,brass,.056,-.014,.001,.031,.079,.017,-.862)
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
  function setLook(look) {
    const tied=look==='bun'
    glasses.visible=updo.visible=tied
    barrette.visible=bob.visible=!tied
  }
  setLook('bob')
  const arms=[arm(-1),arm(1)]
  const api={level:0,speaking:false,listening:false,frame:0,act,setLook}
  const calm=reducedMotion
  let cue='intro',start=0,last=0,open=0,width=0,height=0
  const weights={point:0,wave:0,ear:0,approve:0,palm:0}
  const intentions={...weights}
  function act(value){
    cue=value
    start=clock()/1000
  }
  function animate(ms){
    nextFrame(animate)
    const w=canvas.clientWidth,h=canvas.clientHeight
    if(!w||!h||hidden()||ms-last*1000<16)return
    const t=ms/1000,dt=min(.09,t-last),age=max(0,t-start)
    last=t
    if(width!==w||height!==h){
      width=w;height=h
      renderer.setPixelRatio(min(2,max(1.65,pixelRatio())))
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
    const settled=cue==='rest'||(phase>4.95&&!api.listening)
    let target
    if(settled)target='rest'
    else if(listen)target='ear'
    else if(pleased)target=phase<3.45?'approve':'palm'
    else if(waveHello&&phase<2.25)target='wave'
    else if(retry||phase>3.44)target='palm'
    else target='point'
    for(const k in weights){
      // Ease both ends of the reach, including when an answer interrupts a cue.
      intentions[k]=ease(intentions[k],k===target?1:0,11)
      weights[k]=ease(weights[k],intentions[k],11)
    }
    const {point,wave,ear:hear,approve,palm}=weights
    const active=calm.matches?0:1
    // Optional pose samples for the native motion library. The browser demo retains
    // its continuous clock and the same articulated model.
    const sample=api.sample
    const pulse=sample?.breath ?? sin(2.115*t)*active
    const nod=sin(age*7.5)*Math.exp(-age*.81)*active
    const focus=point*.253+hear*.14+palm*.124
    body.position.y=-1.65+.032*pulse+.055*approve*nod
    body.position.x=-.14+.06*wave-.112*hear+.098*point
    body.rotation.z=.025*wave+.039*hear-.041*point+.008*pulse
    body.rotation.y=.111*point-.094*hear+.042*pulse
    head.rotation.y=focus+.017*pulse+(retry ? .154*nod : 0)+(sample?.turn??0)
    head.rotation.x=-.027+.071*hear+.019*pulse+(pleased ? .137*nod : 0)+(sample?.nod??0)
    head.rotation.z=wave*.094+hear*.162-.135*palm+.031*pulse-.048*approve+(sample?.tilt??0)
    fringe.rotation.z=.02*pulse+.047*nod
    bob.rotation.z=-.016*pulse-.022*nod
    scarf.rotation.z=.034*pulse-.065*nod
    const happyBlink=pleased?abs(phase-.45)*6.4:1
    const blink=calm.matches?1:min(1,abs(t%3.83-1.54)*8.8,abs(t%7.66-2.07)*11.3,happyBlink)
    for(const {draw,brow,s} of eyes){
      draw(sample?.eyes??blink,approve,sample?.gaze??(.034*point+.012*hear+.006*sin(t*1.96)*active),.005*pulse)
      brow.position.y=.228+.046*hear+.016*wave+.012*approve
      brow.rotation.z=(retry ? -.14*s : 0)+s*.045*pulse
    }
    open=ease(open,api.level,27)
    say(sample?.mouth??open,sample?.smile??(.15+.26*wave+.68*approve+.088*palm))
    cloud.position.x=-1.91+.35*sin(t*.311)*active
    sprig.rotation.z=.047*sin(t*1.88)*active
    sun.scale.setScalar(.373+.011*pulse)
    for(const {upper,lower,cuff,hand,fingers,thumb,s,shoulder,elbow,wrist,seamTop} of arms){
      const right=s>0, greet=right?wave:0, lift=right?point+palm:0
      const ok=right?approve:0, cup=right?0:hear
      const down=max(0,1-greet-lift-ok-cup)
      const bend=4*down*(1-down)
      const sweep=sin(5.53*age)*active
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
  nextFrame(animate)
  return api
}
if (typeof module !== 'undefined' && module.exports) module.exports=createGuide
