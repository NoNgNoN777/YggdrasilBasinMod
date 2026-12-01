// Classic scripts keep the atlas usable from file:// without fetch or a local server.
window.basinSeedMap = (() => {
  const el = id => document.getElementById('local-map' + id);
  const canvas = el('-canvas');
  const ctx = canvas.getContext('2d');
  const nextFrame = () => new Promise(resolve => requestAnimationFrame(resolve));
  let engine, seedState, seedKey, selection, generation = 0, displayed;

  const outlines = new Set(["12345_-1_0","12345_0_0","12345_0_-1","12345_-1_-1","12345_1_-1","12345_0_-2","12345_-1_-2","12345_0_1"]);
  el('-highlight').addEventListener('change', () => {
    el('-overlay').hidden = !el('-highlight').checked;
  });

  let x, z, span, cellSize, cellAt, timer, drag, previous;
  const frame = canvas.parentElement;
  const size = 96;

  function updateView() {
    generation++;
    clearTimeout(timer);
    displayed = null;
    const left = x - span / 2, top = z - span / 2;
    if (previous) {
      const dx = (previous.left - left) / span * 100, dy = (previous.top - top) / span * 100;
      canvas.style.transform = 'translate('+dx+'%,'+dy+'%) scale('+previous.span/span+')';
    }
    const overlay = el('-overlay'), markers = document.createDocumentFragment();
    for (let gx=Math.floor((left-1500)/cellSize); gx<=Math.floor((left+span+1500)/cellSize); gx++) {
      for (let gz=Math.floor((top-1500)/cellSize); gz<=Math.floor((top+span+1500)/cellSize); gz++) {
        const b=cellAt(selection.seed,gx,gz), key=[selection.seed,b.gx,b.gz].join('_');
        const px=100*(b.x-left)/span, py=100*(b.z-top)/span;
        const area=document.createElement(outlines.has(key)?'img':'span');
        area.style.cssText='position:absolute;transform:translate(-50%,-50%);left:'+px+'%;top:'+py+'%;width:'+300000/span+'%;height:'+300000/span+'%';
        if(outlines.has(key)){area.src='seed-map/outlines/biome_'+key+'.png';area.alt='';}
        else {area.style.border='1px dashed #fff9';area.style.borderRadius='50%';}
        const pin=document.createElement('span');
        pin.style.cssText='position:absolute;transform:translate(-50%,-50%);width:11px;height:11px;border-radius:50%;background:#ffd343;border:2px solid #39270a;left:'+px+'%;top:'+py+'%';
        markers.append(area,pin);
        if(b.x===selection.x && b.z===selection.z){
          const label=document.createElement('span');label.textContent='Yggdrasil Basin';
          label.style.cssText='position:absolute;white-space:nowrap;transform:translate(-50%,calc(-100% - 8px));background:#312008;color:#ffe18a;padding:1px 5px;border-radius:4px;font-size:12px;left:'+px+'%;top:'+py+'%';
          markers.append(label);
        }
      }
    }
    overlay.replaceChildren(markers);
    el('-location').textContent='Seed '+selection.seed+' · กลางแผนที่ X '+Math.round(x)+' · Z '+Math.round(z)+' · กว้าง '+span.toLocaleString()+' บล็อก';
    el('-in').disabled=span<=750;
    el('-out').disabled=span>=48000;
    el('-status').textContent='กำลังวาด…';
    timer=setTimeout(draw,60);
  }
  function zoom(factor, fx=.5, fy=.5) {
    const next=Math.max(750,Math.min(48000,span*factor));
    x+=(fx-.5)*(span-next); z+=(fy-.5)*(span-next); span=next;
    updateView();
  }
  function home(){x=selection.x;z=selection.z;span=6000;updateView();}
  el('-home').onclick=home;
  el('-in').onclick=()=>zoom(.5);
  el('-out').onclick=()=>zoom(2);
  frame.addEventListener('wheel', e=>{
    e.preventDefault();
    const rect=frame.getBoundingClientRect();
    zoom(e.deltaY<0?.5:2,(e.clientX-rect.left)/rect.width,(e.clientY-rect.top)/rect.height);
  },{passive:false});
  frame.onpointerdown=e=>{
    if(!e.isPrimary||e.button!==0)return;
    frame.setPointerCapture(e.pointerId);
    drag={cx:e.clientX,cy:e.clientY,x,z};
  };
  frame.onpointermove=e=>{
    if(!drag||!e.isPrimary){if(!drag)inspect(e);return;}
    const scale=span/frame.clientWidth;
    x=drag.x-(e.clientX-drag.cx)*scale;z=drag.z-(e.clientY-drag.cy)*scale;updateView();
  };
  frame.onlostpointercapture=()=>{drag=null;};
  frame.onclick=inspect;

  function loadScript(file) {
    return new Promise((resolve, reject) => {
      const script = document.createElement('script');
      script.src = 'seed-map/' + file;
      script.onload = resolve;
      script.onerror = () => { script.remove(); reject(new Error('โหลดไฟล์ ' + file + ' ไม่สำเร็จ')); };
      document.head.append(script);
    });
  }

  async function initialize() {
    if (!window.deepslate) await loadScript('deepslate-0.26.2.js');
    if (typeof basinOverworldData === 'undefined') await loadScript('overworld-1.21.1.js');
    const ds = window.deepslate, data = basinOverworldData;
    for (const [registry, entries] of [[ds.WorldgenRegistries.NOISE, data.noise],
                                      [ds.WorldgenRegistries.DENSITY_FUNCTION, data.density]]) {
      for (const [key, json] of Object.entries(entries)) {
        registry.register(ds.Identifier.parse('minecraft:' + key), () => registry.parse(json));
      }
    }
    return {settings: ds.NoiseGeneratorSettings.fromJson(data.settings),
            source: ds.MultiNoiseBiomeSource.fromJson(data.biomes)};
  }

  async function draw() {
    if (!selection) return;
    const job = ++generation, basin = selection;
    const width = span, left = x - width/2, top = z - width/2;
    const buffer=document.createElement('canvas');
    buffer.width=buffer.height=size;
    const surface=buffer.getContext('2d');
    el('-legend').replaceChildren();
    el('-pick').textContent = 'แตะหรือชี้บนแผนที่เพื่อดูชื่อไบโอมและพิกัด';
    el('-status').textContent = 'กำลังเตรียมข้อมูลไบโอม…';
    try {
      if (!engine) engine = initialize().catch(error => { engine = undefined; throw error; });
      const {settings, source} = await engine;
      if (job !== generation) return;
      if (seedKey !== basin.seed) {
        seedState = new deepslate.RandomState(settings, BigInt(basin.seed));
        seedKey = basin.seed;
      }
      const ids = new Uint8Array(size * size), palette = [], indices = new Map();
      const row = surface.createImageData(size, 1);
      let lastYield = performance.now();
      for (let j = 0; j < size; j++) {
        const z = Math.floor(top + (j + .5) * width / size);
        for (let i = 0; i < size; i++) {
          const x = Math.floor(left + (i + .5) * width / size);
          const name = source.getBiome(x >> 2, 16, z >> 2, seedState.sampler).path;
          let index = indices.get(name);
          if (index === undefined) {
            index = palette.length;
            indices.set(name, index);
            const color = basinOverworldData.colors[name] || '#787878';
            const rgb = parseInt(color.slice(1), 16);
            palette.push({name, color, rgba: [rgb >> 16, (rgb >> 8) & 255, rgb & 255, 255]});
          }
          ids[j * size + i] = index;
          row.data.set(palette[index].rgba, i * 4);
        }
        surface.putImageData(row, 0, j);
        if (performance.now() - lastYield >= 10) {
          el('-status').textContent = 'กำลังวาด ' + Math.floor((j + 1) * 100 / size) + '%';
          await nextFrame();
          if (job !== generation) return;
          lastYield = performance.now();
        }
      }
      canvas.width=canvas.height=size;
      ctx.drawImage(buffer,0,0);
      canvas.style.transform='';
      previous={left,top,span:width};
      displayed = {size, left, top, width, ids, palette};
      for (const {name, color} of [...palette].sort((a,b) => a.name.localeCompare(b.name))) {
        const label = document.createElement('span'), swatch = document.createElement('i');
        swatch.className = 'sw';
        swatch.style.background = color;
        label.append(swatch, ' ' + name.replaceAll('_', ' '));
        el('-legend').append(label);
      }
      el('-status').textContent = 'วาดครบ ' + palette.length + ' ไบโอม';
    } catch (error) {
      if (job === generation) el('-status').textContent = 'วาดแผนที่ไม่สำเร็จ · ' + error.message;
    }
  }

  function inspect(event) {
    if (!displayed) return;
    const {size, left, top, width, ids, palette} = displayed, rect = frame.getBoundingClientRect();
    const cell = n => Math.max(0, Math.min(size - 1, Math.floor(size * n)));
    const i = cell((event.clientX - rect.left) / rect.width), j = cell((event.clientY - rect.top) / rect.height);
    const x = Math.floor(left + (i + .5) * width / size), z = Math.floor(top + (j + .5) * width / size);
    el('-pick').textContent = palette[ids[j * size + i]].name + ' · X ' + x + ' · Z ' + z;
  }
  return {
    setGrid(size, lookup){cellSize=size;cellAt=lookup;},
    reset() { clearTimeout(timer);generation++; drag=previous=selection=displayed=null;ctx.clearRect(0,0,canvas.width,canvas.height);canvas.style.transform=''; el('').hidden = true; },
    open(basin, scroll = true) {
      selection = basin;
      el('').hidden = false;
      el('-title').textContent = basin.label;
      el('-location').textContent = 'Seed ' + basin.seed + ' · X ' + basin.x + ' · Z ' + basin.z;
      if (scroll) el('').scrollIntoView({block:'start'});
      home();
    }
  };
})();
