(function buildRemasteredSlider() {
  const fs = require('fs');
  const path = require('path');

  const PROJECT_ROOT = process.env.AETHER_REFORGED_ROOT || process.cwd();
  const MODELING_DIR = path.join(PROJECT_ROOT, 'modeling');
  const ASSETS_DIR = path.join(PROJECT_ROOT, 'src/main/resources/assets/aether_reforged');
  const GEO_DIR = path.join(ASSETS_DIR, 'geo/entity');
  const ANIM_DIR = path.join(ASSETS_DIR, 'animations/entity');
  const TEX_DIR = path.join(ASSETS_DIR, 'textures/entity');

  [MODELING_DIR, GEO_DIR, ANIM_DIR, TEX_DIR].forEach(d => fs.mkdirSync(d, { recursive: true }));

  const existing = ModelProject.all.find(p => p.name === 'remastered_slider');
  if (existing) existing.select();

  Project.name = 'remastered_slider';
  Project.model_identifier = 'remastered_slider';
  Project.box_uv = false;
  Project.texture_width = 128;
  Project.texture_height = 128;

  Undo.initEdit({ elements: [], outliner: true, textures: [], animations: [] });
  [...Outliner.root].forEach(n => n.remove && n.remove());
  [...Texture.all].forEach(t => t.remove(true));
  [...Animation.all].forEach(a => a.remove(true));

  function createCanvas(w, h) {
    const c = document.createElement('canvas');
    c.width = w;
    c.height = h;
    return c;
  }

  // Deterministic pseudo-random for authentic Minecraft carved stone grain
  function hash2(x, y) {
    let n = (x * 374761393 + y * 668265263) ^ 0x5bf03635;
    n = Math.imul(n ^ (n >>> 13), 1274126177);
    return ((n ^ (n >>> 16)) >>> 0) / 4294967295;
  }

  // Matches authentic vanilla Aether Carved Stone (#6a6a6a..#9e9e9e) + Slider Giant Eye + Spiral Capstone!
  function paintSliderAtlases(isCritical) {
    const baseCanvas = createCanvas(128, 128);
    const glowCanvas = createCanvas(128, 128);
    const ctx = baseCanvas.getContext('2d');
    const gctx = glowCanvas.getContext('2d');
    ctx.imageSmoothingEnabled = false;
    gctx.imageSmoothingEnabled = false;

    const stonePal = ['#6a6a6a', '#737373', '#7b7b7b', '#818181', '#898989', '#929292'];
    const stoneBevelHi = '#b2b2b2';
    const stoneBevelLight = '#9e9e9e';
    const stoneBevelDark = '#575757';
    const stoneCrack = '#404040';
    const pupilDark = '#1c1c1e';
    const pupilMid = '#333338';
    const pupilSpec = '#55555d';

    const glowEdge = isCritical ? '#9e1919' : '#2567d8';
    const glowMid = isCritical ? '#eb3428' : '#4fa3ff';
    const glowBright = isCritical ? '#ff8b78' : '#a8deff';

    function px(target, x, y, w, h, color) {
      target.fillStyle = color;
      target.fillRect(x, y, w, h);
    }

    function glowPx(x, y, w, h, color) {
      px(ctx, x, y, w, h, color);
      px(gctx, x, y, w, h, color);
    }

    function fillStoneGrain(ox, oy, w, h) {
      for (let y = 0; y < h; y++) {
        for (let x = 0; x < w; x++) {
          const r = hash2(ox + x, oy + y);
          const idx = Math.min(stonePal.length - 1, Math.floor(r * stonePal.length));
          px(ctx, ox + x, oy + y, 1, 1, stonePal[idx]);
        }
      }
    }

    function drawCarvedFrame(ox, oy, w, h) {
      fillStoneGrain(ox, oy, w, h);
      // Outer recessed Aether carved border (matches slider_awake.png & carved_stone.png)
      px(ctx, ox, oy, w, 1, stoneBevelLight);
      px(ctx, ox, oy, 1, h, stoneBevelLight);
      px(ctx, ox, oy + h - 1, w, 1, stoneBevelDark);
      px(ctx, ox + w - 1, oy, 1, h, stoneBevelDark);
      px(ctx, ox + 1, oy + 1, w - 2, 1, stoneBevelHi);
      px(ctx, ox + 1, oy + 1, 1, h - 2, stoneBevelHi);
      px(ctx, ox + 1, oy + h - 2, w - 2, 1, stoneCrack);
      px(ctx, ox + w - 2, oy + 1, 1, h - 2, stoneCrack);
      px(ctx, ox + 2, oy + 2, w - 4, 1, stoneCrack);
      px(ctx, ox + 2, oy + 2, 1, h - 4, stoneCrack);
      px(ctx, ox + 2, oy + h - 3, w - 4, 1, stoneBevelLight);
      px(ctx, ox + w - 3, oy + 2, 1, h - 4, stoneBevelLight);
    }

    // 1. [0,0] Iconic Slider Giant Almond Eye Face (32x32)
    drawCarvedFrame(0, 0, 32, 32);
    const ecx = 16, ecy = 16;
    for (let y = 5; y < 27; y++) {
      for (let x = 3; x < 29; x++) {
        const dx = (x - ecx + 0.5) / 11.2;
        const dy = (y - ecy + 0.5) / 6.8;
        const lidDist = Math.abs(dx) * 0.72 + Math.abs(dy);
        const oval = dx * dx + dy * dy;
        const pupilDist = Math.hypot(x - ecx + 0.5, y - ecy + 0.5);
        if (oval <= 1.15 && lidDist <= 1.28) {
          if (oval > 0.92 || lidDist > 1.08) {
            // Carved stone eyelid rim
            px(ctx, x, y, 1, 1, y < ecy ? stoneCrack : stoneBevelHi);
          } else if (pupilDist <= 4.3) {
            // Iconic dark spherical stone pupil with subtle highlight
            let pCol = pupilDark;
            if (pupilDist < 2.2 && x < ecx && y < ecy) pCol = pupilSpec;
            else if (pupilDist < 3.2) pCol = pupilMid;
            px(ctx, x, y, 1, 1, pCol);
          } else {
            // Glowing blue (or critical red) Slider eye sclera
            const eCol = oval > 0.74 ? glowEdge : (oval < 0.45 ? glowBright : glowMid);
            glowPx(x, y, 1, 1, eCol);
          }
        }
      }
    }

    // 2. [32,0] Classic Aether Carved Spiral Stone Plate (32x32 — matches slider_awake.png top!)
    drawCarvedFrame(32, 0, 32, 32);
    px(ctx, 37, 5, 22, 22, stoneCrack);
    for (let y = 6; y < 26; y++) {
      for (let x = 38; x < 58; x++) {
        const r = hash2(x, y);
        glowPx(x, y, 1, 1, r > 0.65 ? glowBright : (r > 0.25 ? glowMid : glowEdge));
      }
    }
    function stoneStrip(x, y, w, h) {
      fillStoneGrain(x, y, w, h);
      px(ctx, x, y, w, 1, stoneBevelHi);
      px(ctx, x, y + h - 1, w, 1, stoneCrack);
    }
    stoneStrip(41, 23, 3, 3);
    stoneStrip(41, 9, 3, 15);
    stoneStrip(41, 9, 14, 3);
    stoneStrip(52, 9, 3, 13);
    stoneStrip(46, 19, 9, 3);
    stoneStrip(46, 14, 3, 8);
    stoneStrip(46, 14, 5, 3);

    // 3. [64,0] Carved Stone Plain / Bottom Cap (32x32)
    drawCarvedFrame(64, 0, 32, 32);
    px(ctx, 72, 8, 16, 16, stoneCrack);
    fillStoneGrain(73, 9, 14, 14);
    px(ctx, 73, 9, 14, 1, stoneBevelDark);
    px(ctx, 73, 22, 14, 1, stoneBevelHi);
    glowPx(77, 13, 6, 6, glowEdge);
    glowPx(78, 14, 4, 4, glowMid);
    glowPx(79, 15, 2, 2, glowBright);

    // 4. [96,0] Carved Stone Edge / Grooved Seam (32x32)
    fillStoneGrain(96, 0, 32, 32);
    px(ctx, 96, 0, 32, 2, stoneBevelHi);
    px(ctx, 96, 30, 32, 2, stoneCrack);
    px(ctx, 96, 13, 32, 6, stoneCrack);
    glowPx(96, 14, 32, 4, glowEdge);
    glowPx(96, 15, 32, 2, glowMid);

    // 5. [0,32] Inner Sentry Core Crystal (32x32)
    for (let y = 32; y < 64; y++) {
      for (let x = 0; x < 32; x++) {
        const d = Math.hypot(x - 15.5, y - 47.5);
        const col = d < 6 ? glowBright : (d < 11 ? glowMid : glowEdge);
        glowPx(x, y, 1, 1, col);
      }
    }
    fillStoneGrain(0, 32, 32, 3);
    fillStoneGrain(0, 61, 32, 3);
    fillStoneGrain(0, 32, 3, 32);
    fillStoneGrain(29, 32, 3, 32);
    px(ctx, 14, 32, 4, 32, stoneBevelDark);
    px(ctx, 0, 46, 32, 4, stoneBevelDark);
    glowPx(12, 44, 8, 8, glowBright);

    // 6. [32,32] Dark Carved Stone Trim / Gyro Ring (32x32)
    fillStoneGrain(32, 32, 32, 32);
    px(ctx, 32, 32, 32, 2, stoneBevelHi);
    px(ctx, 32, 62, 32, 2, stoneCrack);
    px(ctx, 36, 36, 24, 24, stoneBevelDark);
    fillStoneGrain(38, 38, 20, 20);
    glowPx(45, 45, 6, 6, glowMid);
    glowPx(46, 46, 4, 4, glowBright);

    // 7. [64,32] Corner Monolith Pillar (32x32)
    drawCarvedFrame(64, 32, 32, 32);
    px(ctx, 76, 35, 8, 26, stoneCrack);
    glowPx(78, 37, 4, 22, glowEdge);
    glowPx(79, 39, 2, 18, glowMid);
    glowPx(79, 44, 2, 8, glowBright);

    // 8. [96,32] Recessed Aperture / Jaw Vent (32x32)
    drawCarvedFrame(96, 32, 32, 32);
    px(ctx, 100, 40, 24, 16, stoneCrack);
    glowPx(102, 42, 20, 12, glowEdge);
    glowPx(104, 44, 16, 8, glowMid);
    glowPx(108, 46, 8, 4, glowBright);

    return {
      basePng: baseCanvas.toDataURL('image/png'),
      glowPng: glowCanvas.toDataURL('image/png')
    };
  }

  const cyanAtlases = paintSliderAtlases(false);
  const critAtlases = paintSliderAtlases(true);

  const mainTex = new Texture({ name: 'remastered_slider.png' }).fromDataURL(cyanAtlases.basePng).add(false);

  function saveDataUrl(dataUrl, outPath) {
    const b64 = dataUrl.replace(/^data:image\/png;base64,/, '');
    fs.writeFileSync(outPath, Buffer.from(b64, 'base64'));
  }

  saveDataUrl(cyanAtlases.basePng, path.join(TEX_DIR, 'remastered_slider.png'));
  saveDataUrl(cyanAtlases.glowPng, path.join(TEX_DIR, 'remastered_slider_glowmask.png'));
  saveDataUrl(critAtlases.basePng, path.join(TEX_DIR, 'remastered_slider_critical.png'));
  saveDataUrl(critAtlases.glowPng, path.join(TEX_DIR, 'remastered_slider_critical_glowmask.png'));

  function makeGroup(name, origin, parent, rotation) {
    const g = new Group({ name, origin: origin || [0, 0, 0], rotation: rotation || [0, 0, 0] });
    g.init();
    if (parent) g.addTo(parent);
    return g;
  }

  function makeCube(name, from, to, origin, rotation, group, faceUvs) {
    const c = new Cube({
      name,
      from,
      to,
      origin: origin || [0, 0, 0],
      rotation: rotation || [0, 0, 0],
      autouv: 0
    });
    c.init();
    c.addTo(group);
    const defaultUv = faceUvs.all || [32, 0, 64, 32];
    ['north', 'south', 'east', 'west', 'up', 'down'].forEach(side => {
      const rect = faceUvs[side] || defaultUv;
      c.faces[side].texture = mainTex.uuid;
      c.faces[side].uv = [rect[0], rect[1], rect[2], rect[3]];
    });
    return c;
  }

  const UV_EYE = [0, 0, 32, 32];
  const UV_SPIRAL = [32, 0, 64, 32];
  const UV_CAP = [64, 0, 96, 32];
  const UV_EDGE = [96, 0, 128, 32];
  const UV_CORE = [0, 32, 32, 64];
  const UV_TRIM = [32, 32, 64, 64];
  const UV_SHARD = [64, 32, 96, 64];
  const UV_JAW = [96, 32, 128, 64];

  const root = makeGroup('root', [0, 0, 0], null);
  const body = makeGroup('body', [0, 20, 0], root);

  // 1. Radiant Sentry Core & Subtle Stone Gyro Rings (visible through plate seams!)
  const innerCore = makeGroup('inner_core', [0, 20, 0], body);
  makeCube('core_diamond_a', [-6, 14, -6], [6, 26, 6], [0, 20, 0], [45, 45, 0], innerCore, { all: UV_CORE });
  makeCube('core_diamond_b', [-5.5, 14.5, -5.5], [5.5, 25.5, 5.5], [0, 20, 0], [-45, 0, 45], innerCore, { all: UV_CORE });

  const gyroH = makeGroup('core_ring_h', [0, 20, 0], body);
  makeCube('gyro_h_n', [-10, 19, -10], [10, 21, -8], [0, 20, 0], [0, 0, 0], gyroH, { all: UV_TRIM });
  makeCube('gyro_h_s', [-10, 19, 8], [10, 21, 10], [0, 20, 0], [0, 0, 0], gyroH, { all: UV_TRIM });
  makeCube('gyro_h_w', [-10, 19, -8], [-8, 21, 8], [0, 20, 0], [0, 0, 0], gyroH, { all: UV_TRIM });
  makeCube('gyro_h_e', [8, 19, -8], [10, 21, 8], [0, 20, 0], [0, 0, 0], gyroH, { all: UV_TRIM });

  // 2. Front Face Plate with Iconic Giant Slider Eye + Articulated Lower Lid/Jaw
  const faceMask = makeGroup('face_mask', [0, 20, -15], body);
  makeCube('face_upper', [-13, 13, -17.5], [13, 33, -12.5], [0, 20, -15], [0, 0, 0], faceMask, {
    north: [0, 0, 32, 24], south: UV_CAP, east: UV_EDGE, west: UV_EDGE, up: UV_EDGE, down: UV_EDGE
  });
  const jawPlate = makeGroup('jaw_plate', [0, 11, -15], faceMask);
  makeCube('face_lower', [-13, 7, -17.5], [13, 13, -12.5], [0, 11, -15], [0, 0, 0], jawPlate, {
    north: [0, 24, 32, 32], south: UV_JAW, east: UV_EDGE, west: UV_EDGE, up: UV_JAW, down: UV_EDGE
  });

  // 3. Back, Left, Right Plates — ALL carry the iconic vanilla Slider Eye motif!
  const plateBack = makeGroup('plate_back', [0, 20, 15], body);
  makeCube('back_slab', [-13, 7, 12.5], [13, 33, 17.5], [0, 20, 15], [0, 0, 0], plateBack, {
    south: UV_EYE, north: UV_CAP, east: UV_EDGE, west: UV_EDGE, up: UV_EDGE, down: UV_EDGE
  });

  const plateLeft = makeGroup('plate_left', [-15, 20, 0], body);
  makeCube('left_slab', [-17.5, 7, -12.5], [-12.5, 33, 12.5], [-15, 20, 0], [0, 0, 0], plateLeft, {
    west: UV_EYE, east: UV_CAP, north: UV_EDGE, south: UV_EDGE, up: UV_EDGE, down: UV_EDGE
  });

  const plateRight = makeGroup('plate_right', [15, 20, 0], body);
  makeCube('right_slab', [12.5, 7, -12.5], [17.5, 33, 12.5], [15, 20, 0], [0, 0, 0], plateRight, {
    east: UV_EYE, west: UV_CAP, north: UV_EDGE, south: UV_EDGE, up: UV_EDGE, down: UV_EDGE
  });

  // 4. Top Plate (Classic Vanilla Aether Glowing Spiral!) & Bottom Plate
  const plateTop = makeGroup('plate_top', [0, 35, 0], body);
  makeCube('top_slab', [-13, 33, -13], [13, 37.5, 13], [0, 35, 0], [0, 0, 0], plateTop, {
    up: UV_SPIRAL, down: UV_CAP, north: UV_EDGE, south: UV_EDGE, east: UV_EDGE, west: UV_EDGE
  });

  const plateBottom = makeGroup('plate_bottom', [0, 5, 0], body);
  makeCube('bottom_slab', [-13, 2.5, -13], [13, 7, 13], [0, 5, 0], [0, 0, 0], plateBottom, {
    down: UV_CAP, up: UV_CAP, north: UV_EDGE, south: UV_EDGE, east: UV_EDGE, west: UV_EDGE
  });

  // 5. Four Floating Carved Stone Corner Shards
  const shardRing = makeGroup('shard_ring', [0, 20, 0], body);
  const shardCoords = [
    ['shard_fl', -17.5, -17.5],
    ['shard_fr', 17.5, -17.5],
    ['shard_bl', -17.5, 17.5],
    ['shard_br', 17.5, 17.5]
  ];
  shardCoords.forEach(([sname, sx, sz]) => {
    const sg = makeGroup(sname, [sx, 20, sz], shardRing);
    makeCube(sname + '_pillar', [sx - 2.5, 8.5, sz - 2.5], [sx + 2.5, 31.5, sz + 2.5], [sx, 20, sz], [0, 0, 0], sg, {
      north: UV_SHARD, south: UV_SHARD, east: UV_SHARD, west: UV_SHARD, up: UV_TRIM, down: UV_TRIM
    });
  });

  // --- Animations (all 10 clips) ---
  function addAnim(name, loopMode, length, tracks) {
    const anim = new Animation({ name, loop: loopMode, length }).add(false);
    Object.entries(tracks).forEach(([groupName, channels]) => {
      const grp = Group.all.find(g => g.name === groupName);
      if (!grp) return;
      const animator = anim.getBoneAnimator(grp);
      Object.entries(channels).forEach(([channel, keys]) => {
        keys.forEach(([time, x, y, z, interp]) => {
          animator.addKeyframe({
            channel,
            time,
            interpolation: interp || 'catmullrom',
            data_points: [{ x: String(x), y: String(y), z: String(z) }]
          });
        });
      });
    });
    return anim;
  }

  addAnim('dormant', 'loop', 1.0, {
    body: { position: [[0, 0, -2.5, 0, 'linear']] },
    face_mask: { position: [[0, 0, 0, 2, 'linear']] },
    plate_back: { position: [[0, 0, 0, -2, 'linear']] },
    plate_left: { position: [[0, 2, 0, 0, 'linear']] },
    plate_right: { position: [[0, -2, 0, 0, 'linear']] },
    plate_top: { position: [[0, 0, -2, 0, 'linear']] },
    plate_bottom: { position: [[0, 0, 2, 0, 'linear']] },
    shard_fl: { position: [[0, 2.5, 0, 2.5, 'linear']] },
    shard_fr: { position: [[0, -2.5, 0, 2.5, 'linear']] },
    shard_bl: { position: [[0, 2.5, 0, -2.5, 'linear']] },
    shard_br: { position: [[0, -2.5, 0, -2.5, 'linear']] }
  });

  addAnim('awaken', 'hold', 1.6, {
    body: {
      position: [[0, 0, -2.5, 0], [0.4, 0, -2, 0], [0.9, 0, 5, 0], [1.6, 0, 2, 0]],
      rotation: [[0, 0, 0, 0], [0.25, 0, 4, 0], [0.45, 0, -4, 0], [0.75, 0, 0, 0]]
    },
    inner_core: { rotation: [[0, 0, 0, 0], [1.6, 0, 360, 0, 'linear']] },
    face_mask: { position: [[0, 0, 0, 2], [0.6, 0, 0, -2.5], [1.6, 0, 0, -1]] },
    plate_back: { position: [[0, 0, 0, -2], [0.6, 0, 0, 2.5], [1.6, 0, 0, 1]] },
    plate_left: { position: [[0, 2, 0, 0], [0.6, -3, 0, 0], [1.6, -1.5, 0, 0]] },
    plate_right: { position: [[0, -2, 0, 0], [0.6, 3, 0, 0], [1.6, 1.5, 0, 0]] },
    plate_top: { position: [[0, 0, -2, 0], [0.6, 0, 3, 0], [1.6, 0, 1.5, 0]] },
    plate_bottom: { position: [[0, 0, 2, 0], [0.6, 0, -2.5, 0], [1.6, 0, -1, 0]] },
    shard_ring: { rotation: [[0, 0, 0, 0], [1.6, 0, 180, 0]] }
  });

  addAnim('idle', 'loop', 2.4, {
    body: { position: [[0, 0, 2, 0], [1.2, 0, 4.5, 0], [2.4, 0, 2, 0]] },
    inner_core: { rotation: [[0, 0, 0, 0, 'linear'], [2.4, 180, 360, 0, 'linear']] },
    core_ring_h: { rotation: [[0, 0, 0, 0, 'linear'], [2.4, 0, 360, 0, 'linear']] },
    plate_left: { position: [[0, -1, 0, 0], [1.2, -2.2, 0, 0], [2.4, -1, 0, 0]] },
    plate_right: { position: [[0, 1, 0, 0], [1.2, 2.2, 0, 0], [2.4, 1, 0, 0]] },
    plate_top: { position: [[0, 0, 1, 0], [1.2, 0, 2.2, 0], [2.4, 0, 1, 0]] },
    shard_ring: { rotation: [[0, 0, 0, 0, 'linear'], [2.4, 0, -90, 0, 'linear']] }
  });

  addAnim('charge_windup', 'hold', 0.75, {
    body: { position: [[0, 0, 2, 0], [0.55, 0, 1, 6], [0.75, 0, 0, 8]], rotation: [[0, 0, 0, 0], [0.75, 12, 0, 0]] },
    plate_left: { rotation: [[0, 0, 0, 0], [0.75, 0, -20, 0]], position: [[0, -1, 0, 0], [0.75, 1, 0, -3]] },
    plate_right: { rotation: [[0, 0, 0, 0], [0.75, 0, 20, 0]], position: [[0, 1, 0, 0], [0.75, -1, 0, -3]] },
    inner_core: { rotation: [[0, 0, 0, 0, 'linear'], [0.75, 0, 360, 0, 'linear']] }
  });

  addAnim('charge_dash', 'loop', 0.4, {
    body: { rotation: [[0, -14, 0, 0, 'linear']], position: [[0, 0, 0, -3, 'linear']] },
    plate_left: { rotation: [[0, 0, -24, 0, 'linear']], position: [[0, 1.5, 0, -4, 'linear']] },
    plate_right: { rotation: [[0, 0, 24, 0, 'linear']], position: [[0, -1.5, 0, -4, 'linear']] },
    inner_core: { rotation: [[0, 0, 0, 0, 'linear'], [0.4, 0, 360, 0, 'linear']] },
    shard_ring: { rotation: [[0, 0, 0, 0, 'linear'], [0.4, 0, 360, 0, 'linear']] }
  });

  addAnim('slam', 'hold', 1.8, {
    body: { position: [[0, 0, 2, 0], [0.7, 0, 22, 0], [0.95, 0, 24, 0], [1.12, 0, -4, 0, 'linear'], [1.35, 0, 0, 0], [1.8, 0, 2, 0]] },
    plate_left: { position: [[0, -1, 0, 0], [0.85, -6, 2, 0], [1.12, -1.5, -1.5, 0], [1.8, -1, 0, 0]] },
    plate_right: { position: [[0, 1, 0, 0], [0.85, 6, 2, 0], [1.12, 1.5, -1.5, 0], [1.8, 1, 0, 0]] },
    plate_top: { position: [[0, 0, 1, 0], [0.85, 0, 6, 0], [1.12, 0, 0, 0], [1.8, 0, 1, 0]] },
    shard_ring: { rotation: [[0, 0, 0, 0], [0.9, 0, 270, 0], [1.8, 0, 360, 0]] }
  });

  addAnim('plate_barrage', 'hold', 1.5, {
    shard_ring: { rotation: [[0, 0, 0, 0, 'linear'], [1.5, 0, 720, 0, 'linear']] },
    shard_fl: { position: [[0, 0, 0, 0], [0.5, -9, 3, -9], [1.1, -11, 0, -11], [1.5, 0, 0, 0]] },
    shard_fr: { position: [[0, 0, 0, 0], [0.5, 9, 3, -9], [1.1, 11, 0, -11], [1.5, 0, 0, 0]] },
    shard_bl: { position: [[0, 0, 0, 0], [0.5, -9, 3, 9], [1.1, -11, 0, 11], [1.5, 0, 0, 0]] },
    shard_br: { position: [[0, 0, 0, 0], [0.5, 9, 3, 9], [1.1, 11, 0, 11], [1.5, 0, 0, 0]] },
    inner_core: { rotation: [[0, 0, 0, 0, 'linear'], [1.5, 360, 720, 0, 'linear']] }
  });

  addAnim('rune_beam', 'loop', 1.6, {
    body: { position: [[0, 0, 5, 0, 'linear']] },
    face_mask: { position: [[0, 0, 2.5, -2.5, 'linear']] },
    jaw_plate: { position: [[0, 0, -6, -1.5, 'linear']], rotation: [[0, 22, 0, 0, 'linear']] },
    plate_left: { position: [[0, -5, 0, 4, 'linear']], rotation: [[0, 0, 24, 0, 'linear']] },
    plate_right: { position: [[0, 5, 0, 4, 'linear']], rotation: [[0, 0, -24, 0, 'linear']] },
    inner_core: { rotation: [[0, 0, 0, 0, 'linear'], [1.6, 0, 720, 0, 'linear']] }
  });

  addAnim('phase_transition', 'hold', 2.1, {
    body: {
      position: [[0, 0, 2, 0], [0.5, 0, 9, 0], [1.1, 0, 12, 0], [2.1, 0, 4, 0]],
      rotation: [[0, 0, 0, 0], [0.3, 0, 8, 5], [0.6, 0, -8, -5], [0.9, 0, 9, 0], [1.3, 0, 0, 0]]
    },
    plate_left: { position: [[0, -1, 0, 0], [1.0, -8, 2, 0], [2.1, -4, 1, 0]], rotation: [[0, 0, 0, 0], [1.0, 0, 0, -14], [2.1, 0, 0, -6]] },
    plate_right: { position: [[0, 1, 0, 0], [1.0, 8, 2, 0], [2.1, 4, 1, 0]], rotation: [[0, 0, 0, 0], [1.0, 0, 0, 14], [2.1, 0, 0, 6]] },
    plate_top: { position: [[0, 0, 1, 0], [1.0, 0, 8, 0], [2.1, 0, 4, 0]] },
    plate_back: { position: [[0, 0, 0, 1], [1.0, 0, 0, 7], [2.1, 0, 0, 3]] },
    shard_ring: { rotation: [[0, 0, 0, 0, 'linear'], [2.1, 0, 540, 0, 'linear']] }
  });

  addAnim('staggered', 'loop', 1.6, {
    body: { position: [[0, 0, -3, 0], [0.8, 0, -4, 0], [1.6, 0, -3, 0]], rotation: [[0, -12, 0, 5], [0.8, -14, 0, -4], [1.6, -12, 0, 5]] },
    face_mask: { position: [[0, 0, -2.5, -4]], rotation: [[0, -20, 0, 0]] },
    plate_left: { position: [[0, -6, -5, 0]], rotation: [[0, 0, 0, -30]] },
    plate_right: { position: [[0, 6, -5, 0]], rotation: [[0, 0, 0, 30]] },
    plate_top: { position: [[0, 0, -2, 5]], rotation: [[0, 20, 0, 10]] },
    plate_back: { position: [[0, 0, -4, 5]], rotation: [[0, 22, 0, 0]] }
  });

  Undo.finishEdit('Restore Aether-faithful Remastered Slider v2');
  Canvas.updateAll();

  const bbmodelText = Codecs.project.compile();
  fs.writeFileSync(path.join(MODELING_DIR, 'remastered_slider.bbmodel'), bbmodelText, 'utf8');
  const geoRaw = Codecs.bedrock.compile();
  fs.writeFileSync(path.join(GEO_DIR, 'remastered_slider.geo.json'), geoRaw, 'utf8');
  const animObj = Animator.buildFile(null, Animation.all.map(a => a.name));
  fs.writeFileSync(path.join(ANIM_DIR, 'remastered_slider.animation.json'), JSON.stringify(animObj, null, 2), 'utf8');

  return {
    ok: true,
    cubes: Cube.all.length,
    groups: Group.all.length,
    animations: Animation.all.map(a => a.name)
  };
})();
