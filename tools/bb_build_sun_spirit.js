(function buildRemasteredSunSpiritV3() {
  const fs = require('fs');
  const path = require('path');

  const PROJECT_ROOT = process.env.AETHER_REFORGED_ROOT || process.cwd();
  const MODELING_DIR = path.join(PROJECT_ROOT, 'modeling');
  const ASSETS_DIR = path.join(PROJECT_ROOT, 'src/main/resources/assets/aether_reforged');
  const GEO_DIR = path.join(ASSETS_DIR, 'geo/entity');
  const ANIM_DIR = path.join(ASSETS_DIR, 'animations/entity');
  const TEX_DIR = path.join(ASSETS_DIR, 'textures/entity');

  [MODELING_DIR, GEO_DIR, ANIM_DIR, TEX_DIR].forEach(d => fs.mkdirSync(d, { recursive: true }));

  let proj = ModelProject.all.find(x => x.name === 'remastered_sun_spirit');
  if (proj) proj.select();

  // TRUE 1:1 MINECRAFT PIXEL DENSITY (1 Blockbench unit = 1 crisp texture pixel on 128x128 sheet!)
  // Inspired by Aether Bedrock Mobs (Spirit genie-sovereign silhouette + Crystalite Golem rune lines +
  // Aether Dragon alpha-cutout curling filigree/flames) while staying 100% faithful to vanilla Sun Spirit!
  Project.name = 'remastered_sun_spirit';
  Project.model_identifier = 'remastered_sun_spirit';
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

  // Exact 1:1 pixel-density 128x128 atlas layout:
  // [0..12, 0..12]    : Head Front Face (12x12 — fierce charred-iron brow visor, blazing slit eyes, furnace mouth!)
  // [12..24, 0..12]   : Living Stylized Pixel Flame Tile (12x12 — smooth layered bands, zero harsh static!)
  // [24..44, 0..16]   : Royal Furnace Chestplate Front (20x16 — Spirit.png bold gold-framed armor + glowing Solar Gem!)
  // [44..64, 0..16]   : Furnace Backplate & Spine Vents (20x16)
  // [64..76, 0..12]   : Broad Pauldron Armor w/ Glowing Aether Runes (12x12 — Crystalite Golem rune-line homage!)
  // [76..88, 0..12]   : Heavy Furnace Bracer / Gauntlet (12x12)
  // [88..104, 0..16]  : Swirling Genie-Vortex Elemental Tail Texture (16x16 — crisp layered swirl bands!)
  // [104..116, 0..12] : Fiery Fist / Elemental Arm Core (12x12)
  // [0..26, 16..34]   : Alpha-Cutout Sweeping Curling Flame-Crown & Solar Horns Front (26x18 — Aether Dragon filigree!)
  // [26..48, 16..34]  : Alpha-Cutout Sweeping Shoulder Flame Plume / Curling Ribbon (22x18)
  // [48..66, 16..34]  : Alpha-Cutout Swirling Vortex Flame Tendril & Wrist Flame Cuff (18x18)
  // [0..54, 40..94]   : MASTERPIECE 54x54 ALPHA-CUTOUT CELESTIAL SUN WHEEL HALO (or 12-Point Ice Mandala when Frozen!)
  // [56..72, 40..56]  : Articulated Furnace Jaw Grille & Flame Beard Cutout (16x16)

  function paintSunSpiritAtlasesV3(mode) {
    // mode: 'fire' | 'supernova' | 'frozen'
    const baseCanvas = createCanvas(128, 128);
    const glowCanvas = createCanvas(128, 128);
    const ctx = baseCanvas.getContext('2d');
    const gctx = glowCanvas.getContext('2d');
    ctx.imageSmoothingEnabled = false;
    gctx.imageSmoothingEnabled = false;

    const isFrozen = mode === 'frozen';
    const isP2 = mode === 'supernova';

    // Authentic Vanilla Aether sun_spirit.png & frozen_sun_spirit.png palettes — clean, smooth, luminous!
    const fDeep = isFrozen ? '#237db8' : (isP2 ? '#b82104' : '#ab1200');
    const fDark = isFrozen ? '#3ca5e0' : (isP2 ? '#eb4c00' : '#db3606');
    const fMid  = isFrozen ? '#64ccf0' : (isP2 ? '#ff8b0f' : '#f57e00');
    const fHi   = isFrozen ? '#9ee8fa' : (isP2 ? '#ffd23f' : '#ffbd33');
    const fCore = isFrozen ? '#e8fcff' : (isP2 ? '#ffffff' : '#fff099');

    const ironDeep = isFrozen ? '#212d3a' : '#242428';
    const ironDark = isFrozen ? '#314254' : '#35353a';
    const ironMid  = isFrozen ? '#465d75' : '#46464d';
    const ironLight = isFrozen ? '#6a87a6' : '#62626b';
    const ironHi   = isFrozen ? '#9cc0e0' : '#858591';

    const goldDark = isFrozen ? '#2f6a99' : '#9c5c0c';
    const goldMid  = isFrozen ? '#58a8db' : '#e09b1c';
    const goldHi   = isFrozen ? '#a8ebff' : '#ffd84d';

    const eyeColor = isFrozen ? '#ff382b' : (isP2 ? '#ffffff' : '#fff28c');

    function px(target, x, y, w, h, color) {
      target.fillStyle = color;
      target.fillRect(x, y, w, h);
    }
    function glowPx(x, y, w, h, color) {
      px(ctx, x, y, w, h, color);
      px(gctx, x, y, w, h, color);
    }

    // Stylized, smooth hand-painted pixel flames (ZERO noisy confetti static!)
    function fillCleanFlame(ox, oy, w, h, brightCenter) {
      for (let y = 0; y < h; y++) {
        for (let x = 0; x < w; x++) {
          const nx = (x + 0.5) / w - 0.5;
          const ny = (y + 0.5) / h;
          const swirl = Math.sin(nx * 7.5 + ny * 5.0) * 0.14;
          const heat = (brightCenter ? (1.0 - Math.hypot(nx * 1.4, ny - 0.45)) : (1.0 - ny * 0.85)) + swirl;
          let col = fDeep;
          if (heat > 0.78) col = fCore;
          else if (heat > 0.56) col = fHi;
          else if (heat > 0.34) col = fMid;
          else if (heat > 0.14) col = fDark;
          if (!isFrozen) glowPx(ox + x, oy + y, 1, 1, col);
          else { px(ctx, ox + x, oy + y, 1, 1, col); if (heat > 0.62) px(gctx, ox + x, oy + y, 1, 1, col); }
        }
      }
    }

    // 1. [0,0, 12x12] Fierce 1:1 Sun Spirit Head Face (iconic dark charred-iron brow + blazing eyes!)
    fillCleanFlame(0, 0, 12, 12, true);
    // Bold dark charred-iron crown brow visor + gold trim accent
    px(ctx, 0, 2, 12, 3, ironDark);
    px(ctx, 1, 2, 10, 1, ironHi);
    px(ctx, 1, 3, 10, 1, goldMid);
    px(ctx, 5, 2, 2, 2, goldHi);
    // Deep iron eye recesses & blazing narrow deity eyes
    px(ctx, 1, 5, 4, 2, ironDeep);
    px(ctx, 7, 5, 4, 2, ironDeep);
    glowPx(2, 5, 3, 1, fHi);
    glowPx(3, 5, 2, 1, eyeColor);
    glowPx(7, 5, 3, 1, fHi);
    glowPx(7, 5, 2, 1, eyeColor);
    // Iron cheek plates framing lower fiery chin
    px(ctx, 0, 5, 1, 6, ironMid);
    px(ctx, 11, 5, 1, 6, ironMid);
    // Furnace mouth glow behind articulated jaw
    px(ctx, 3, 8, 6, 3, ironDeep);
    glowPx(4, 9, 4, 2, fCore);

    // 2. [12,0, 12x12] Clean Stylized Living Flame Body Core
    fillCleanFlame(12, 0, 12, 12, false);

    // 3. [24,0, 20x16] Royal Solar-Furnace Chestplate Front (Spirit.png broad bold gem-in-gold armor aesthetic!)
    fillCleanFlame(24, 0, 20, 16, true);
    // Heavy charred-iron upper collar & chest plates with crisp 1px gold trim
    px(ctx, 24, 0, 20, 2, ironMid);
    px(ctx, 25, 0, 18, 1, ironHi);
    px(ctx, 24, 2, 20, 1, goldMid);
    // Left & right sculpted furnace pectoral plates
    px(ctx, 24, 3, 7, 6, ironDark);
    px(ctx, 25, 4, 5, 4, ironMid);
    px(ctx, 25, 3, 5, 1, goldHi);
    px(ctx, 37, 3, 7, 6, ironDark);
    px(ctx, 38, 4, 5, 4, ironMid);
    px(ctx, 38, 3, 5, 1, goldHi);
    // Glowing Crystalite-style vertical rune slit on chest armor!
    glowPx(27, 5, 2, 2, fHi);
    glowPx(39, 5, 2, 2, fHi);
    // Bold Central Golden-Framed Solar Heart Gem (iconic Spirit.png centerpiece!)
    px(ctx, 31, 3, 6, 7, goldDark);
    px(ctx, 32, 4, 4, 5, goldHi);
    glowPx(32, 4, 4, 5, fMid);
    glowPx(33, 5, 2, 3, fCore);
    // Furnace Rib Vents & Ornate Gold-Rimmed Waist Belt!
    px(ctx, 26, 10, 16, 2, ironDeep);
    glowPx(28, 10, 3, 2, fHi);
    glowPx(33, 10, 2, 2, fCore);
    glowPx(37, 10, 3, 2, fHi);
    px(ctx, 25, 12, 18, 3, goldDark);
    px(ctx, 26, 13, 16, 1, goldHi);
    px(ctx, 32, 12, 4, 3, ironDark);
    glowPx(33, 12, 2, 3, fCore);

    // 4. [44,0, 20x16] Charred-Iron Backplate & Glowing Solar Rune Spine
    px(ctx, 44, 0, 20, 16, ironDark);
    px(ctx, 45, 1, 18, 14, ironMid);
    px(ctx, 45, 1, 18, 1, ironHi);
    px(ctx, 44, 2, 20, 1, goldMid);
    px(ctx, 44, 13, 20, 1, goldMid);
    // Glowing Aether rune spine down center of backplate
    px(ctx, 52, 3, 4, 10, ironDeep);
    glowPx(53, 4, 2, 8, fHi);
    glowPx(53, 6, 2, 4, fCore);

    // 5. [64,0, 12x12] Massive Broad Pauldron Plate w/ Glowing 1px Aether Rune Pattern (Crystalite Golem style!)
    px(ctx, 64, 0, 12, 12, ironDark);
    px(ctx, 65, 1, 10, 10, ironMid);
    px(ctx, 65, 1, 10, 1, ironHi);
    // Bold 1px golden bevel borders
    px(ctx, 64, 0, 12, 1, goldHi);
    px(ctx, 64, 11, 12, 1, goldDark);
    px(ctx, 64, 10, 12, 1, goldMid);
    // Crisp glowing geometric Aether rune etched cleanly into the pauldron!
    px(ctx, 67, 3, 6, 6, ironDeep);
    glowPx(68, 4, 4, 1, fHi);
    glowPx(68, 7, 4, 1, fHi);
    glowPx(68, 4, 1, 4, fHi);
    glowPx(71, 4, 1, 4, fHi);
    glowPx(69, 5, 2, 2, fCore);

    // 6. [76,0, 12x12] Heavy Furnace Bracer / Gauntlet w/ Golden Bands
    px(ctx, 76, 0, 12, 12, ironDark);
    px(ctx, 77, 1, 10, 10, ironMid);
    px(ctx, 76, 1, 12, 2, goldMid);
    px(ctx, 76, 1, 12, 1, goldHi);
    px(ctx, 76, 9, 12, 2, goldMid);
    px(ctx, 78, 4, 8, 4, ironDeep);
    glowPx(79, 5, 6, 2, fHi);
    glowPx(80, 5, 4, 2, fCore);

    // 7. [88,0, 16x16] Swirling Genie-Vortex Elemental Lower Body (smooth stepped diagonal energy bands like Spirit.png!)
    for (let y = 0; y < 16; y++) {
      for (let x = 0; x < 16; x++) {
        const band = ((x + y * 2) % 8);
        const fade = y / 16.0;
        let col = fMid;
        if (band < 2) col = fade < 0.5 ? fCore : fHi;
        else if (band < 4) col = fHi;
        else if (band < 6) col = fMid;
        else col = fDark;
        if (y > 12) col = (band < 3) ? fMid : fDeep;
        if (!isFrozen) glowPx(88 + x, y, 1, 1, col);
        else { px(ctx, 88 + x, y, 1, 1, col); if (band < 2) px(gctx, 88 + x, y, 1, 1, col); }
      }
    }

    // 8. [104,0, 12x12] Elemental Arm / Fiery Fist Core
    fillCleanFlame(104, 0, 12, 12, true);
    // Subtle dark-iron knuckle band across fist
    px(ctx, 104, 2, 12, 2, ironDark);
    px(ctx, 105, 2, 10, 1, goldMid);

    // 9. [0,16, 26x18] ALPHA-CUTOUT CURLING SOLAR CROWN & FLAME HORNS (Aether Dragon filigree style!)
    // Sweeping golden-iron curved solar horns flanking a tall stylized 3-tongue living flame crest!
    // Left & Right sweeping horns
    for (let i = 0; i < 8; i++) {
      const lx = 7 - i;
      const rx = 18 + i;
      const hy = 31 - Math.round(Math.pow(i / 7, 1.35) * 11);
      px(ctx, lx, hy, 2, 3, ironDark);
      px(ctx, lx, hy, 1, 2, goldHi);
      px(ctx, rx, hy, 2, 3, ironDark);
      px(ctx, rx + 1, hy, 1, 2, goldHi);
    }
    // Delicate glowing solar curls hovering above horn tips
    glowPx(0, 18, 2, 2, fCore);
    glowPx(24, 18, 2, 2, fCore);
    // Tall sculpted 3-tongue pixel-art flame crown in center
    function drawFlameTongue(cx, baseY, height, halfW) {
      for (let i = 0; i < height; i++) {
        const t = i / height;
        const w = Math.max(1, Math.round(halfW * (1.0 - t * 0.85)));
        const sway = Math.round(Math.sin(t * Math.PI * 1.4) * 1.2);
        const y = baseY - i;
        for (let dx = -w; dx <= w; dx++) {
          const edge = Math.abs(dx) === w;
          const col = t > 0.72 ? fHi : (edge ? fDark : (Math.abs(dx) <= w * 0.4 ? fCore : fMid));
          glowPx(cx + sway + dx, y, 1, 1, col);
        }
      }
    }
    drawFlameTongue(13, 33, 17, 3.2);
    drawFlameTongue(8, 33, 12, 2.2);
    drawFlameTongue(18, 33, 12, 2.2);

    // 10. [26,16, 20x18] ALPHA-CUTOUT SWEPT SHOULDER FLAME PLUME (firmly rooted at bottom-left x=26,y=33 -> arching UP & OUT!)
    // Anchored golden scroll collar at (26..32, 30..33)
    px(ctx, 26, 31, 6, 3, goldMid);
    px(ctx, 27, 31, 4, 1, goldHi);
    px(ctx, 26, 33, 6, 1, goldDark);
    // Solid continuous sweeping flame-wing plume arching smoothly from pauldron root!
    for (let y = 16; y < 34; y++) {
      for (let x = 26; x < 46; x++) {
        const lx = x - 26;
        const ly = 33 - y;
        // Arching upward curve: yCenter(lx) rises cleanly from 2 up to 14
        const curveY = 2.0 + Math.sin(Math.min(1.0, lx / 17.0) * Math.PI * 0.65) * 12.5;
        const thickness = 3.2 * (1.0 - Math.min(1.0, lx / 19.0) * 0.78);
        const dy = Math.abs(ly - curveY);
        if (lx >= 1 && lx <= 18 && dy <= thickness) {
          const col = dy > thickness * 0.62 ? fDark : (ly > curveY ? fCore : fHi);
          glowPx(x, y, 1, 1, col);
        }
      }
    }

    // 11. [48,16, 18x18] ALPHA-CUTOUT CURLING VORTEX FLAME RIBBON (solid continuous wave!)
    for (let y = 16; y < 34; y++) {
      for (let x = 48; x < 66; x++) {
        const t = (33 - y) / 17.0;
        const cx = 51 + t * 11.5 + Math.sin(t * Math.PI * 2.0) * 2.0;
        const dx = Math.abs(x - cx);
        const halfW = 1.6 * (1.0 - t * 0.45);
        if (dx <= halfW) {
          glowPx(x, y, 1, 1, dx < 0.6 ? fCore : (t > 0.65 ? fHi : fMid));
        }
      }
    }

    // 12. [56,40, 16x16] Articulated Furnace Jaw Grille & Tapered Flame Beard Cutout
    px(ctx, 59, 41, 10, 5, ironDark);
    px(ctx, 60, 41, 8, 1, goldMid);
    glowPx(60, 42, 8, 3, fHi);
    glowPx(62, 43, 4, 1, fCore);
    px(ctx, 61, 42, 1, 3, ironDeep);
    px(ctx, 64, 42, 1, 3, ironDeep);
    px(ctx, 67, 42, 1, 3, ironDeep);
    // Clean compact downward flame beard (4px tall, never hides the chest Solar Gem!)
    for (let i = 0; i < 4; i++) {
      const w = 3 - i;
      glowPx(64 - w, 46 + i, w * 2, 1, i < 2 ? fHi : fMid);
    }

    // 13. [0,40, 54x54] MASTERPIECE CONTINUOUS-SDF ALPHA-CUTOUT CELESTIAL SUN WHEEL HALO (ZERO GAPS!)
    const scx = 26.5, scy = 66.5;
    for (let y = 40; y < 94; y++) {
      for (let x = 0; x < 54; x++) {
        const dx = x - scx;
        const dy = y - scy;
        const r = Math.hypot(dx, dy);
        // Solid continuous dark-iron & glowing-gold inner ring (r = 12.6 .. 16.6)
        if (r >= 12.6 && r <= 16.6) {
          if (r < 13.6 || r > 15.7) {
            px(ctx, x, y, 1, 1, ironDark);
          } else if (r >= 14.3 && r <= 15.1) {
            glowPx(x, y, 1, 1, fCore);
          } else {
            px(ctx, x, y, 1, 1, goldMid);
          }
          continue;
        }
        // Continuous exact-pixel evaluation of all 12 sculpted tapering solar rays (zero sparse diagonal holes!)
        if (r > 15.6 && r <= 26.8) {
          let ang = Math.atan2(dx, -dy);
          if (ang < 0) ang += Math.PI * 2;
          const sectorStep = Math.PI / 6; // 30 degrees per ray (12 rays)
          const idx = Math.round(ang / sectorStep) % 12;
          const isMajor = (idx % 2 === 0);
          const maxLen = isMajor ? 10.6 : 6.2;
          const t = (r - 15.8) / maxLen;
          if (t >= 0 && t <= 1.0) {
            let centerAng = idx * sectorStep;
            if (!isFrozen && isMajor) {
              centerAng += Math.sin(t * Math.PI) * 0.10;
            }
            let dAng = Math.abs(ang - centerAng);
            if (dAng > Math.PI) dAng = Math.PI * 2 - dAng;
            const perpDist = dAng * r;
            const halfW = (isMajor ? 2.6 : 1.75) * (1.0 - t * 0.88);
            if (perpDist <= halfW) {
              if (t < 0.18 && isMajor && perpDist <= 1.3) {
                px(ctx, x, y, 1, 1, ironDark);
              } else {
                const isEdge = perpDist > halfW * 0.62;
                const col = isEdge ? (isMajor ? fDark : goldDark) : (t < 0.45 ? fCore : fHi);
                glowPx(x, y, 1, 1, col);
              }
            }
          }
        }
      }
    }

    return {
      basePng: baseCanvas.toDataURL('image/png'),
      glowPng: glowCanvas.toDataURL('image/png')
    };
  }

  const fireAtlases = paintSunSpiritAtlasesV3('fire');
  const p2Atlases = paintSunSpiritAtlasesV3('supernova');
  const frozenAtlases = paintSunSpiritAtlasesV3('frozen');
  const mainTex = new Texture({ name: 'remastered_sun_spirit.png' }).fromDataURL(fireAtlases.basePng).add(false);

  function saveDataUrl(dataUrl, outPath) {
    const b64 = dataUrl.replace(/^data:image\/png;base64,/, '');
    fs.writeFileSync(outPath, Buffer.from(b64, 'base64'));
  }

  saveDataUrl(fireAtlases.basePng, path.join(TEX_DIR, 'remastered_sun_spirit.png'));
  saveDataUrl(fireAtlases.glowPng, path.join(TEX_DIR, 'remastered_sun_spirit_glowmask.png'));
  saveDataUrl(p2Atlases.basePng, path.join(TEX_DIR, 'remastered_sun_spirit_supernova.png'));
  saveDataUrl(p2Atlases.glowPng, path.join(TEX_DIR, 'remastered_sun_spirit_supernova_glowmask.png'));
  saveDataUrl(frozenAtlases.basePng, path.join(TEX_DIR, 'remastered_sun_spirit_frozen.png'));
  saveDataUrl(frozenAtlases.glowPng, path.join(TEX_DIR, 'remastered_sun_spirit_frozen_glowmask.png'));

  function makeGroup(name, origin, parent, rotation) {
    const g = new Group({ name, origin: origin || [0, 0, 0], rotation: rotation || [0, 0, 0] });
    g.init();
    if (parent) g.addTo(parent);
    return g;
  }

  function makeCube(name, from, to, origin, rotation, group, faceUvs) {
    const c = new Cube({
      name, from, to,
      origin: origin || [0, 0, 0],
      rotation: rotation || [0, 0, 0],
      autouv: 0
    });
    c.init();
    c.addTo(group);
    const defaultUv = faceUvs.all || [12, 0, 24, 12];
    ['north', 'south', 'east', 'west', 'up', 'down'].forEach(side => {
      const rect = faceUvs[side] !== undefined ? faceUvs[side] : defaultUv;
      if (rect === null) {
        c.faces[side].texture = null;
      } else {
        c.faces[side].texture = mainTex.uuid;
        c.faces[side].uv = [rect[0], rect[1], rect[2], rect[3]];
      }
    });
    return c;
  }

  function makeCardXY(name, x0, y0, x1, y1, z, origin, rotation, group, uvRect, flipX) {
    const u0 = flipX ? uvRect[2] : uvRect[0];
    const u1 = flipX ? uvRect[0] : uvRect[2];
    const v0 = uvRect[1], v1 = uvRect[3];
    return makeCube(name, [x0, y0, z], [x1, y1, z], origin, rotation, group, {
      north: [u0, v0, u1, v1],
      south: [u1, v0, u0, v1],
      east: null, west: null, up: null, down: null
    });
  }

  const UV_FACE = [0, 0, 12, 12];
  const UV_FIRE = [12, 0, 24, 12];
  const UV_CHEST = [24, 0, 44, 16];
  const UV_BACK = [44, 0, 64, 16];
  const UV_PAULDRON = [64, 0, 76, 12];
  const UV_BRACER = [76, 0, 88, 12];
  const UV_VORTEX = [88, 0, 104, 16];
  const UV_FIST = [104, 0, 116, 12];
  const UV_CROWN_CARD = [0, 16, 26, 34];
  const UV_PLUME_CARD = [26, 16, 46, 34];
  const UV_WISP_CARD = [48, 16, 66, 34];
  const UV_SUN_WHEEL = [0, 40, 54, 94];
  const UV_JAW_CARD = [56, 40, 72, 56];

  // --- Commanding 1:1 Pixel-Density Genie-Sovereign Sun Spirit (~52 units = ~3.25 blocks tall!) ---
  const root = makeGroup('root', [0, 0, 0], null);
  const body = makeGroup('body', [0, 26, 0], root);

  // 1. Broad Royal Furnace Chestplate (Spirit.png silhouette!) + Raised Solar Heart Gem Boss
  const torso = makeGroup('torso', [0, 26, 0], body);
  makeCube('torso_main', [-10, 21, -6], [10, 37, 6], [0, 29, 0], [0, 0, 0], torso, {
    north: UV_CHEST, south: UV_BACK, east: UV_BACK, west: UV_BACK, up: UV_BACK, down: UV_FIRE
  });
  // Bold sculpted golden-rimmed chest gem frame protruding cleanly in 3D!
  const solarHeart = makeGroup('solar_heart', [0, 31.5, -6.4], torso);
  makeCube('heart_boss', [-3.0, 28.5, -7.4], [3.0, 34.5, -5.8], [0, 31.5, -6.4], [0, 0, 0], solarHeart, {
    north: [31, 3, 37, 10], all: [64, 0, 76, 3]
  });
  // Bold golden-trimmed royal waist belt protruding cleanly around lower torso
  makeCube('waist_belt', [-10.5, 21.5, -6.5], [10.5, 24.5, 6.5], [0, 23, 0], [0, 0, 0], torso, {
    north: [25, 12, 43, 15], south: [45, 12, 63, 15], all: [25, 12, 43, 15]
  });

  // 2. Clean Tapered 3-Tier Genie-Vortex Elemental Lower Body (Spirit.png iconic floating genie tail!)
  const tailMid = makeGroup('tail_mid', [0, 21.5, 0], torso);
  makeCube('vortex_tier_1', [-7.5, 14.5, -5.0], [7.5, 21.5, 5.0], [0, 21.5, 0], [0, 0, 0], tailMid, { all: UV_VORTEX });
  makeCube('vortex_tier_2', [-5.2, 8.5, -3.8], [5.2, 15.0, 3.8], [0, 14.8, 0], [0, 18, 0], tailMid, { all: UV_VORTEX });
  const tailLow = makeGroup('tail_lower', [0, 9.0, 0], tailMid);
  makeCube('vortex_tier_3', [-3.0, 3.0, -2.5], [3.0, 9.0, 2.5], [0, 9.0, 0], [-10, 36, 0], tailLow, { all: UV_VORTEX });

  // Sweeping Alpha-Cutout Curling Flame Ribbons orbiting his genie vortex!
  const vortexOrbit = makeGroup('vortex_orbit', [0, 14.0, 0], torso);
  for (let i = 0; i < 4; i++) {
    const deg = i * 90;
    const rad = deg * Math.PI / 180;
    const rx = Math.sin(rad) * 8.5;
    const rz = Math.cos(rad) * 8.5;
    makeCardXY('vortex_ribbon_' + i, rx - 7.5, 6.0, rx + 7.5, 22.0, rz, [rx, 14.0, rz], [0, deg, 0], vortexOrbit, UV_WISP_CARD, i % 2 === 1);
  }

  // 3. Fierce 1:1 Crowned Solar Head + Articulated Cutout Furnace Jaw + Sweeping Cutout Flame-Horn Crown!
  const head = makeGroup('head', [0, 37.5, 0], torso);
  makeCube('head_base', [-6.0, 37.5, -6.0], [6.0, 49.5, 6.0], [0, 43.5, 0], [0, 0, 0], head, {
    north: UV_FACE, south: UV_FIRE, east: UV_FIRE, west: UV_FIRE, up: UV_FIRE, down: UV_FIRE
  });
  // Articulated Furnace Jaw & Flickering Flame Beard Cutout
  const jaw = makeGroup('jaw', [0, 40.5, -5.5], head);
  makeCardXY('jaw_plate', -6.5, 31.0, 6.5, 43.0, -6.4, [0, 40.5, -5.5], [0, 0, 0], jaw, UV_JAW_CARD, false);

  // Clean Single Sweeping Alpha-Cutout Solar Horn & 3-Tongue Flame Crown arching gracefully BACKWARD (+X tilts +Y to +Z)
  makeCardXY('crown_front_xy', -13.0, 47.0, 13.0, 65.0, -1.5, [0, 49.0, -1.5], [12, 0, 0], head, UV_CROWN_CARD, false);

  // 4. Broad Rune-Etched Pauldrons + Anchored Sweeping Shoulder Flame Plumes + Heavy Furnace Arms!
  function buildGenieArm(sideSign) {
    const s = sideSign; // -1 = left, +1 = right
    const prefix = s < 0 ? 'left' : 'right';
    const ax = s * 15.2;
    const arm = makeGroup('arm_' + prefix, [ax, 33.5, 0], torso);
    makeCube('pauldron_' + prefix,
      [s < 0 ? -20.8 : 10.2, 31.2, -5.8], [s < 0 ? -10.2 : 20.8, 39.2, 5.8],
      [ax, 35.0, 0], [0, 0, -s * 10], arm, { all: UV_PAULDRON });
    // Sweeping Alpha-Cutout Shoulder Flame Plume anchored FIRMLY on top of the pauldron, arching outward!
    // Left side (s = -1): inner root at x=-15 -> sweeps LEFT to x=-33 (flipX = false because north face u0->u1 maps right->left!)
    makeCardXY('shoulder_plume_' + prefix,
      s < 0 ? -33.0 : 15.0, 38.0, s < 0 ? -15.0 : 33.0, 54.0, 0.0,
      [s * 15.5, 38.5, 0.0], [0, s * 14, 0], arm, UV_PLUME_CARD, s > 0);
    // Fiery upper arm
    makeCube('upper_arm_' + prefix,
      [ax - 3.4, 21.5, -3.4], [ax + 3.4, 31.8, 3.4],
      [ax, 31.5, 0], [0, 0, 0], arm, { all: UV_FIRE });
    // Heavy Furnace Forearm Bracer + Sculpted Fist (natural FORWARD elbow flex via +X on downward limb!)
    const forearm = makeGroup('forearm_' + prefix, [ax, 21.5, 0], arm);
    makeCube('bracer_' + prefix,
      [ax - 4.2, 11.5, -4.2], [ax + 4.2, 21.5, 4.2],
      [ax, 21.5, 0], [16, 0, 0], forearm, { all: UV_BRACER });
    makeCardXY('wrist_flare_' + prefix,
      ax - 7.5, 8.0, ax + 7.5, 22.0, -3.0,
      [ax, 15.0, -3.0], [16, s * 20, 0], forearm, UV_WISP_CARD, s < 0);
    makeCube('fist_' + prefix,
      [ax - 3.6, 5.5, -5.4], [ax + 3.6, 12.2, 1.8],
      [ax, 11.5, -2.0], [18, 0, 0], forearm, { all: UV_FIST });
  }
  buildGenieArm(-1);
  buildGenieArm(1);

  // 5. MASTERPIECE 54x54 ALPHA-CUTOUT CELESTIAL SUN WHEEL HALO (rotating cleanly behind shoulders!)
  const sunHalo = makeGroup('sun_halo', [0, 37.5, 9.2], torso);
  makeCardXY('sun_wheel_card', -27.0, 10.5, 27.0, 64.5, 9.2, [0, 37.5, 9.2], [0, 0, 0], sunHalo, UV_SUN_WHEEL, false);

  // --- All 9 Required Animations ---
  function addAnim(name, loopMode, length, tracks) {
    const anim = new Animation({ name, loop: loopMode, length }).add(false);
    Object.entries(tracks).forEach(([groupName, channels]) => {
      const grp = Group.all.find(g => g.name === groupName);
      if (!grp) return;
      const animator = anim.getBoneAnimator(grp);
      Object.entries(channels).forEach(([channel, keys]) => {
        keys.forEach(([time, x, y, z, interp]) => {
          animator.addKeyframe({
            channel, time, interpolation: interp || 'catmullrom',
            data_points: [{ x: String(x), y: String(y), z: String(z) }]
          });
        });
      });
    });
    return anim;
  }

  // Verified Sign Convention: +X swings downward arms FORWARD (-Z); -X leans body/head FORWARD (-Z)!
  addAnim('idle', 'loop', 2.4, {
    body: { position: [[0, 0, 2, 0], [1.2, 0, 6, 0], [2.4, 0, 2, 0]] },
    tail_mid: { rotation: [[0, -6, 0, -4], [1.2, -12, 0, 4], [2.4, -6, 0, -4]] },
    tail_lower: { rotation: [[0, -10, 0, 6], [1.2, -18, 0, -6], [2.4, -10, 0, 6]] },
    vortex_orbit: { rotation: [[0, 0, 0, 0, 'linear'], [2.4, 0, 360, 0, 'linear']] },
    arm_left: { rotation: [[0, 16, 0, -10], [1.2, 24, 0, -16], [2.4, 16, 0, -10]] },
    arm_right: { rotation: [[0, 16, 0, 10], [1.2, 24, 0, 16], [2.4, 16, 0, 10]] },
    sun_halo: { rotation: [[0, 0, 0, 0, 'linear'], [2.4, 0, 0, 360, 'linear']] }
  });

  addAnim('solar_barrage', 'hold', 1.4, {
    torso: { rotation: [[0, 0, 20, 0], [0.45, 0, -22, 0], [0.95, 0, 22, 0], [1.4, 0, 0, 0]] },
    arm_left: { rotation: [[0, 96, 0, -8], [0.45, 20, 0, -14], [0.95, 98, 0, -8], [1.4, 16, 0, -10]] },
    arm_right: { rotation: [[0, 20, 0, 14], [0.45, 98, 0, 8], [0.95, 20, 0, 14], [1.4, 16, 0, 10]] },
    jaw: { position: [[0, 0, 0, 0], [0.45, 0, -1.5, 0], [0.95, 0, -1.8, 0], [1.4, 0, 0, 0]] },
    vortex_orbit: { rotation: [[0, 0, 0, 0, 'linear'], [1.4, 0, 540, 0, 'linear']] },
    sun_halo: { rotation: [[0, 0, 0, 0, 'linear'], [1.4, 0, 0, 360, 'linear']] }
  });

  addAnim('flare_whip', 'hold', 1.5, {
    torso: { rotation: [[0, 0, 46, 0], [0.65, -12, -52, 0], [1.5, 0, 0, 0]] },
    arm_right: { rotation: [[0, 76, 32, 42], [0.65, 72, -46, -34], [1.5, 16, 0, 10]] },
    arm_left: { rotation: [[0, 44, -24, -36], [0.65, 84, 34, -40], [1.5, 16, 0, -10]] },
    jaw: { position: [[0, 0, 0, 0], [0.65, 0, -2.0, 0], [1.5, 0, 0, 0]] },
    sun_halo: { rotation: [[0, 0, 0, 0, 'linear'], [1.5, 0, 0, 540, 'linear']] }
  });

  addAnim('sun_pillars', 'hold', 1.6, {
    body: { position: [[0, 0, 2, 0], [0.6, 0, 10, 0], [1.6, 0, 2, 0]] },
    arm_left: { rotation: [[0, 16, 0, -10], [0.55, 156, 0, -20], [1.1, 150, 0, -18], [1.6, 16, 0, -10]] },
    arm_right: { rotation: [[0, 16, 0, 10], [0.55, 156, 0, 20], [1.1, 150, 0, 18], [1.6, 16, 0, 10]] },
    jaw: { position: [[0, 0, 0, 0], [0.6, 0, -2.2, 0], [1.6, 0, 0, 0]] },
    sun_halo: { rotation: [[0, 0, 0, 0, 'linear'], [1.6, 0, 0, 720, 'linear']] }
  });

  addAnim('supernova_meteor', 'hold', 2.1, {
    body: { position: [[0, 0, 2, 0], [0.85, 0, 16, 0], [1.3, 0, 12, 0], [1.6, 0, 2, 0], [2.1, 0, 2, 0]] },
    torso: { rotation: [[0, 0, 0, 0], [0.85, 10, 0, 0], [1.35, -16, 0, 0], [2.1, 0, 0, 0]] },
    arm_left: { rotation: [[0, 20, 0, -12], [0.85, 162, 0, -14], [1.35, 52, 0, -8], [2.1, 16, 0, -10]] },
    arm_right: { rotation: [[0, 20, 0, 12], [0.85, 162, 0, 14], [1.35, 52, 0, 8], [2.1, 16, 0, 10]] },
    jaw: { position: [[0, 0, 0, 0], [0.85, 0, -2.5, 0], [1.4, 0, -2.0, 0], [2.1, 0, 0, 0]] },
    vortex_orbit: { rotation: [[0, 0, 0, 0, 'linear'], [2.1, 0, 720, 0, 'linear']] },
    sun_halo: { rotation: [[0, 0, 0, 0, 'linear'], [2.1, 0, 0, 1080, 'linear']] }
  });

  addAnim('helios_beam', 'loop', 1.8, {
    body: { position: [[0, 0, 8, 0, 'linear']] },
    head: { rotation: [[0, -10, 0, 0, 'linear']] },
    jaw: { position: [[0, 0, -2.6, 0, 'linear']] },
    arm_left: { rotation: [[0, 32, 30, -44, 'linear']] },
    arm_right: { rotation: [[0, 32, -30, 44, 'linear']] },
    vortex_orbit: { rotation: [[0, 0, 0, 0, 'linear'], [1.8, 0, 720, 0, 'linear']] },
    sun_halo: { rotation: [[0, 0, 0, 0, 'linear'], [1.8, 0, 0, 720, 'linear']] }
  });

  addAnim('frost_volley', 'hold', 1.7, {
    torso: { rotation: [[0, 0, 24, 0], [0.5, 0, -24, 0], [1.0, 0, 24, 0], [1.35, 0, -24, 0], [1.7, 0, 0, 0]] },
    arm_left: { rotation: [[0, 104, 0, -10], [0.5, 24, 0, -14], [1.0, 106, 0, -10], [1.7, 16, 0, -10]] },
    arm_right: { rotation: [[0, 24, 0, 14], [0.5, 106, 0, 10], [1.0, 24, 0, 14], [1.35, 106, 0, 10], [1.7, 16, 0, 10]] },
    jaw: { position: [[0, 0, -1.5, 0], [0.85, 0, -2.0, 0], [1.7, 0, 0, 0]] }
  });

  addAnim('phase_transition', 'hold', 2.1, {
    body: { position: [[0, 0, 2, 0], [0.9, 0, 18, 0], [2.1, 0, 6, 0]] },
    torso: { rotation: [[0, 0, 0, 0], [0.9, 16, 0, 0], [2.1, 0, 0, 0]] },
    jaw: { position: [[0, 0, 0, 0], [0.9, 0, -2.8, 0], [2.1, 0, 0, 0]] },
    arm_left: { rotation: [[0, 16, 0, -10], [0.9, 122, 24, -52], [2.1, 16, 0, -10]] },
    arm_right: { rotation: [[0, 16, 0, 10], [0.9, 122, -24, 52], [2.1, 16, 0, 10]] },
    vortex_orbit: { rotation: [[0, 0, 0, 0, 'linear'], [2.1, 0, 1080, 0, 'linear']] },
    sun_halo: { rotation: [[0, 0, 0, 0, 'linear'], [2.1, 0, 0, 1080, 'linear']] }
  });

  addAnim('frozen_stagger', 'loop', 1.6, {
    body: { position: [[0, 0, -6, 0], [0.8, 0, -7, 0], [1.6, 0, -6, 0]], rotation: [[0, -18, 0, 0, 'linear']] },
    head: { rotation: [[0, -26, 0, 0, 'linear']] },
    arm_left: { rotation: [[0, 18, 0, -16, 'linear']] },
    arm_right: { rotation: [[0, 18, 0, 16, 'linear']] },
    sun_halo: { rotation: [[0, -18, 0, 15, 'linear']] }
  });

  Undo.finishEdit('Build Aether Bedrock Mobs style Sun Spirit v3');
  Canvas.updateAll();

  const bbmodelText = Codecs.project.compile();
  fs.writeFileSync(path.join(MODELING_DIR, 'remastered_sun_spirit.bbmodel'), bbmodelText, 'utf8');
  const geoRaw = Codecs.bedrock.compile();
  fs.writeFileSync(path.join(GEO_DIR, 'remastered_sun_spirit.geo.json'), geoRaw, 'utf8');
  const animObj = Animator.buildFile(null, Animation.all.map(a => a.name));
  fs.writeFileSync(path.join(ANIM_DIR, 'remastered_sun_spirit.animation.json'), JSON.stringify(animObj, null, 2), 'utf8');

  return {
    ok: true,
    cubes: Cube.all.length,
    groups: Group.all.length,
    animations: Animation.all.map(a => a.name)
  };
})();
