(function buildRemasteredValkyrieQueenV3() {
  const fs = require('fs');
  const path = require('path');

  const PROJECT_ROOT = process.env.AETHER_REFORGED_ROOT || process.cwd();
  const MODELING_DIR = path.join(PROJECT_ROOT, 'modeling');
  const ASSETS_DIR = path.join(PROJECT_ROOT, 'src/main/resources/assets/aether_reforged');
  const GEO_DIR = path.join(ASSETS_DIR, 'geo/entity');
  const ANIM_DIR = path.join(ASSETS_DIR, 'animations/entity');
  const TEX_DIR = path.join(ASSETS_DIR, 'textures/entity');

  [MODELING_DIR, GEO_DIR, ANIM_DIR, TEX_DIR].forEach(d => fs.mkdirSync(d, { recursive: true }));

  let proj = ModelProject.all.find(x => x.name === 'remastered_valkyrie_queen');
  if (proj) proj.select();

  // TRUE 1:1 MINECRAFT PIXEL DENSITY (1 Blockbench unit = 1 crisp texture pixel on a 128x128 sheet!)
  // Inspired by Aether Bedrock Mobs: crisp chunky 1px shading, clean heroic armor silhouettes,
  // and delicate alpha-cutout pixel-art planes for sculpted feathered wings, ornate crown, halo & ribbons!
  Project.name = 'remastered_valkyrie_queen';
  Project.model_identifier = 'remastered_valkyrie_queen';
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

  // Exact 1:1 pixel-density atlas layout (128x128):
  // [0..8, 0..8]      : Head Front Face (8x8 — authentic Minecraft 1:1 pixel density!)
  // [8..16, 0..8]     : Head Hair Side/Back/Top (8x8)
  // [16..26, 0..14]   : Chest Cuirass Front (10x14 — clean bold iron-silver + gold crest + gem!)
  // [26..36, 0..14]   : Chest Back / Plate Armor (10x14)
  // [36..44, 0..14]   : Greave / Leg Plate (4x14) + Pauldron (6x6 at [44..50, 0..6])
  // [44..52, 6..18]   : Arm Skin + Armored Gauntlet (4x12)
  // [52..62, 0..16]   : Royal Cloak / Tabard (10x16 — scalloped gold-trimmed alpha cutout!)
  // [0..24, 16..42]   : Ornate Alpha-Cutout Crown Front & Side Wing Crests + Radiant Halo (24x26)
  // [0..44, 44..84]   : HUGE Sculpted Alpha-Cutout Angelic Primary Wing (44x40 — scalloped layered feathers!)
  // [44..72, 44..72]  : Sculpted Alpha-Cutout Lower Angelic Wing (28x28)
  // [72..120, 0..48]  : Ornate Valkyrie Lance (blade, winged guard cutout, gold shaft) & Winged Buckler (16x16)
  // [72..120, 48..84] : Flowing Hair Curtain Cutout (12x16) + Floating Golden Shoulder Ribbons (14x16)

  function paintValkyrieAtlasesV3(isAscended) {
    const baseCanvas = createCanvas(128, 128);
    const glowCanvas = createCanvas(128, 128);
    const ctx = baseCanvas.getContext('2d');
    const gctx = glowCanvas.getContext('2d');
    ctx.imageSmoothingEnabled = false;
    gctx.imageSmoothingEnabled = false;

    // Authentic Vanilla Aether Valkyrie Queen palette — clean, luminous, zero harsh noise!
    const wPure = '#ffffff';
    const wLight = '#f4f7ff';
    const wMid = '#e1e8fc';
    const wShade = '#bcc5df';
    const wDeep = '#8e9ab8';

    const skinHi = '#ffeedc';
    const skinMid = '#f6dfc9';
    const skinShade = '#dfb99f';

    const eyeDeep = '#273a91';
    const eyeMid = '#4463d4';
    const eyeGlow = '#7ce2ff';

    const ironDeep = '#34363d';
    const ironDark = '#474a54';
    const ironMid = '#636775';
    const ironLight = '#8f96a8';
    const ironHi = '#c8d0e0';

    const leatherDark = '#4a3525';
    const leatherMid = '#6d4f38';

    const goldDark = '#94620a';
    const goldMid = '#dda920';
    const goldLight = '#ffd84d';
    const goldHi = '#fff5b3';

    const gemDeep = isAscended ? '#1d9ae8' : '#2e6ad6';
    const gemMid = isAscended ? '#6ee6ff' : '#63a8ff';
    const gemBright = isAscended ? '#eefeff' : '#d6f2ff';

    function px(target, x, y, w, h, color) {
      target.fillStyle = color;
      target.fillRect(x, y, w, h);
    }
    function glowPx(x, y, w, h, color) {
      px(ctx, x, y, w, h, color);
      px(gctx, x, y, w, h, color);
    }

    // 1. [0,0, 8x8] Authentic 1:1 Minecraft Valkyrie Queen Face (clean, serene, iconic!)
    px(ctx, 0, 0, 8, 8, skinMid);
    px(ctx, 1, 2, 6, 5, skinHi);
    px(ctx, 1, 7, 6, 1, skinShade);
    // Pearlescent silver-white hair bangs & side frame
    px(ctx, 0, 0, 8, 2, wMid);
    px(ctx, 1, 0, 6, 1, wLight);
    px(ctx, 0, 2, 1, 6, wMid);
    px(ctx, 7, 2, 1, 6, wMid);
    px(ctx, 0, 5, 1, 3, wShade);
    px(ctx, 7, 5, 1, 3, wShade);
    // Silver brow fillet + golden center jewel (1:1 vanilla valkyrie_queen.png homage!)
    px(ctx, 0, 1, 8, 1, ironMid);
    px(ctx, 3, 1, 2, 1, goldLight);
    // Crisp sapphire eyes (vanilla 2x1 eyes with white sclera!)
    px(ctx, 1, 4, 1, 1, wPure);
    px(ctx, 2, 4, 1, 1, eyeMid);
    px(ctx, 5, 4, 1, 1, eyeMid);
    px(ctx, 6, 4, 1, 1, wPure);
    px(ctx, 1, 3, 2, 1, wDeep);
    px(ctx, 5, 3, 2, 1, wDeep);
    if (isAscended) {
      glowPx(2, 4, 1, 1, eyeGlow);
      glowPx(5, 4, 1, 1, eyeGlow);
    }
    px(ctx, 3, 6, 2, 1, '#d19a8a');

    // 2. [8,0, 8x8] Silver-White Flowing Hair Tile (1:1 crisp vertical pixel strands)
    px(ctx, 8, 0, 8, 8, wMid);
    px(ctx, 8, 0, 8, 1, wPure);
    px(ctx, 9, 0, 1, 8, wLight);
    px(ctx, 11, 1, 1, 7, wShade);
    px(ctx, 13, 0, 1, 8, wLight);
    px(ctx, 15, 1, 1, 7, wDeep);
    px(ctx, 8, 7, 8, 1, wShade);

    // 3. [16,0, 10x14] Bold Royal Valkyrie Cuirass Front (1:1 pixel density — Spirit.png bold gem-in-gold armor style!)
    px(ctx, 16, 0, 10, 14, ironMid);
    // Neckline & white gorget collar
    px(ctx, 19, 0, 4, 1, skinHi);
    px(ctx, 18, 1, 6, 1, wLight);
    px(ctx, 17, 2, 8, 1, goldMid);
    // Sculpted silver breastplate highlight
    px(ctx, 17, 3, 8, 5, ironLight);
    px(ctx, 18, 3, 6, 4, ironHi);
    px(ctx, 16, 3, 1, 11, ironDark);
    px(ctx, 25, 3, 1, 11, ironDark);
    // Bold golden chest wing-frame + glowing sapphire/celestial chest gem!
    px(ctx, 19, 3, 4, 4, goldMid);
    px(ctx, 18, 4, 6, 2, goldLight);
    glowPx(20, 4, 2, 2, gemMid);
    glowPx(20, 4, 1, 1, gemBright);
    // Segmented charcoal waist armor
    px(ctx, 17, 8, 8, 2, ironDark);
    px(ctx, 18, 8, 6, 1, ironLight);
    // Bold war-belt + golden center gem buckle
    px(ctx, 16, 10, 10, 2, leatherDark);
    px(ctx, 17, 10, 8, 1, leatherMid);
    px(ctx, 19, 9, 4, 3, goldMid);
    px(ctx, 20, 10, 2, 1, goldHi);
    glowPx(20, 10, 2, 1, isAscended ? gemBright : goldHi);
    // Lower white-silver tunic peek
    px(ctx, 18, 12, 6, 2, wLight);
    px(ctx, 17, 12, 1, 2, goldMid);
    px(ctx, 24, 12, 1, 2, goldMid);

    // 4. [26,0, 10x14] Backplate & Side Plate Armor (1:1 crisp beveled iron + gold trim)
    px(ctx, 26, 0, 10, 14, ironMid);
    px(ctx, 26, 0, 10, 1, ironHi);
    px(ctx, 26, 13, 10, 1, ironDeep);
    px(ctx, 26, 0, 1, 14, ironDark);
    px(ctx, 35, 0, 1, 14, ironDark);
    px(ctx, 29, 2, 4, 10, ironLight);
    px(ctx, 30, 2, 2, 10, ironHi);
    px(ctx, 26, 2, 10, 1, goldMid);
    px(ctx, 26, 10, 10, 1, goldMid);
    glowPx(30, 5, 2, 3, gemMid);

    // 5. [36,0, 4x14] Sculpted Greave / Leg Plate (1:1 pixel density)
    px(ctx, 36, 0, 4, 14, ironDark);
    px(ctx, 37, 0, 2, 13, ironMid);
    px(ctx, 37, 1, 1, 11, ironLight);
    // Golden knee guard & boot trim
    px(ctx, 36, 5, 4, 2, goldMid);
    px(ctx, 37, 5, 2, 1, goldHi);
    px(ctx, 36, 11, 4, 1, goldMid);
    px(ctx, 36, 12, 4, 2, ironDeep);

    // 6. [44,0, 6x6] Curved Layered Pauldron (1:1 crisp iron + bold gold border + rune glow!)
    px(ctx, 44, 0, 6, 6, ironDark);
    px(ctx, 45, 1, 4, 4, ironMid);
    px(ctx, 45, 1, 4, 1, ironHi);
    px(ctx, 44, 0, 6, 1, goldLight);
    px(ctx, 44, 5, 6, 1, goldMid);
    glowPx(46, 2, 2, 2, gemMid);
    glowPx(46, 2, 1, 1, gemBright);

    // 7. [44,6, 4x12] Smooth Arm + Armored Gauntlet (1:1)
    px(ctx, 44, 6, 4, 6, skinMid);
    px(ctx, 45, 6, 2, 6, skinHi);
    px(ctx, 44, 12, 4, 1, goldLight);
    px(ctx, 44, 13, 4, 5, ironMid);
    px(ctx, 45, 13, 2, 4, ironHi);
    px(ctx, 44, 17, 4, 1, ironDeep);

    // 8. [52,0, 10x16] Scalloped Alpha-Cutout Royal Cloak & Tabard (1:1 crisp embroidered hem!)
    px(ctx, 52, 0, 10, 13, wMid);
    px(ctx, 54, 0, 6, 12, wLight);
    px(ctx, 55, 0, 4, 11, wPure);
    px(ctx, 52, 0, 1, 13, goldMid);
    px(ctx, 61, 0, 1, 13, goldMid);
    // Scalloped pointed royal hem (alpha transparent corners!)
    px(ctx, 53, 13, 8, 1, goldMid);
    px(ctx, 54, 14, 6, 1, goldLight);
    px(ctx, 55, 15, 4, 1, goldDark);
    // Glowing Aether diamond emblem down center
    px(ctx, 56, 3, 2, 1, goldLight);
    px(ctx, 55, 4, 4, 2, goldMid);
    glowPx(56, 4, 2, 2, gemMid);
    px(ctx, 56, 6, 2, 1, goldLight);
    px(ctx, 56, 9, 2, 2, goldLight);

    // 9. [0,16, 14x8] Alpha-Cutout Ornate 5-Point Golden Valkyrie Crown Front (Aether Dragon style filigree!)
    // Row 0..7 at y=16..23, x=0..13
    px(ctx, 2, 22, 10, 2, goldMid);
    px(ctx, 3, 22, 8, 1, goldHi);
    // Side flaring prongs + tall central spire with glowing gem
    px(ctx, 1, 20, 2, 2, goldLight);
    px(ctx, 11, 20, 2, 2, goldLight);
    px(ctx, 0, 19, 1, 2, goldHi);
    px(ctx, 13, 19, 1, 2, goldHi);
    px(ctx, 4, 19, 2, 3, goldMid);
    px(ctx, 8, 19, 2, 3, goldMid);
    px(ctx, 4, 18, 1, 1, goldHi);
    px(ctx, 9, 18, 1, 1, goldHi);
    px(ctx, 6, 17, 2, 5, goldLight);
    px(ctx, 6, 16, 2, 1, goldHi);
    glowPx(6, 19, 2, 2, gemBright);

    // 10. [14,16, 14x10] Alpha-Cutout Sweeping Feathered Temple Wing Crest (pair of delicate angelic ear-wings!)
    // Painted cleanly with curved silhouette & individual scalloped feather tips
    const earWingRows = [
      '..........WWWW',
      '.......GGGWWWW',
      '....GGGWWWWWWW',
      '..GGWWWWWWWSW.',
      '.GWWWWWWWSS...',
      'GGWWWWWWSS....',
      '.WWWWWWSS.....',
      '..WWWWSS......',
      '...WWWS.......',
      '....WW........'
    ];
    earWingRows.forEach((row, ry) => {
      for (let rx = 0; rx < row.length; rx++) {
        const ch = row[rx];
        if (ch === 'G') px(ctx, 14 + rx, 16 + ry, 1, 1, goldLight);
        else if (ch === 'W') px(ctx, 14 + rx, 16 + ry, 1, 1, wPure);
        else if (ch === 'S') px(ctx, 14 + rx, 16 + ry, 1, 1, wShade);
      }
    });

    // 11. [28,16, 14x14] Alpha-Cutout Radiant Celestial Halo Ring (true circular crisp pixel ring with 4 star points!)
    const hcx = 34.5, hcy = 22.5;
    for (let y = 16; y < 30; y++) {
      for (let x = 28; x < 42; x++) {
        const d = Math.hypot(x - hcx, y - hcy);
        if (d >= 4.4 && d <= 6.2) {
          const isInner = d < 5.3;
          glowPx(x, y, 1, 1, isInner ? (isAscended ? gemBright : goldHi) : (isAscended ? gemMid : goldMid));
        }
      }
    }
    // 4 subtle cardinal sparkle tips on halo
    [[34, 16], [35, 16], [34, 29], [35, 29], [28, 22], [28, 23], [41, 22], [41, 23]].forEach(([hx, hy]) => {
      glowPx(hx, hy, 1, 1, wPure);
    });

    // 12. [0,44, 44x40] LUSH SCULPTED ALPHA-CUTOUT ANGELIC PRIMARY WING (solid covert plumage + crisp scalloped primary tips!)
    function drawSolidFeather(x0, y0, x1, y1, width, isTipGlow) {
      const steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0)) * 3;
      for (let i = 0; i <= steps; i++) {
        const t = i / steps;
        const fx = x0 + (x1 - x0) * t;
        const fy = y0 + (y1 - y0) * t;
        const taper = width * (1.0 - t * 0.52);
        for (let dy = -Math.ceil(taper); dy <= Math.ceil(taper); dy++) {
          const py = Math.round(fy + dy);
          const pxPos = Math.round(fx);
          if (pxPos < 0 || pxPos >= 44 || py < 44 || py >= 84) continue;
          if (Math.abs(dy) <= taper) {
            let col = wLight;
            if (dy < -taper * 0.3) col = wPure;
            else if (dy > taper * 0.55) col = wDeep;
            else if (dy > taper * 0.15) col = wShade;
            if (isTipGlow && t > 0.74) {
              glowPx(pxPos, py, 1, 1, t > 0.88 ? gemBright : gemMid);
            } else {
              px(ctx, pxPos, py, 1, 1, col);
            }
          }
        }
      }
    }
    // 1) Lush solid sculpted inner covert body (fills all holes inside the wing cleanly!)
    for (let x = 1; x <= 31; x++) {
      const topY = Math.round(60 - Math.sin((x / 34) * Math.PI * 0.78) * 14);
      const botY = Math.round(69 - Math.sin((x / 34) * Math.PI * 0.65) * 8 + (x < 14 ? (14 - x) * 0.25 : 0));
      for (let y = topY + 2; y <= botY; y++) {
        const rel = (y - topY) / Math.max(1, botY - topY);
        const col = rel < 0.35 ? wPure : (rel < 0.72 ? wLight : wMid);
        px(ctx, x, y, 1, 1, col);
      }
    }
    // 2) Broad overlapping sculpted primary flight feathers with crisp scalloped trailing tips!
    drawSolidFeather(3, 63, 15, 81, 3.0, isAscended);
    drawSolidFeather(8, 61, 21, 79, 3.1, isAscended);
    drawSolidFeather(13, 58, 28, 76, 3.1, isAscended);
    drawSolidFeather(17, 55, 34, 71, 3.1, isAscended);
    drawSolidFeather(20, 52, 39, 65, 3.0, isAscended);
    drawSolidFeather(21, 49, 42, 58, 2.8, isAscended);
    drawSolidFeather(18, 47, 43, 51, 2.5, isAscended);
    drawSolidFeather(13, 48, 38, 46, 2.2, isAscended);
    // 3) Subtle feather tier scallop shadow lines inside the covert body
    for (let x = 5; x <= 29; x++) {
      const ridge1 = Math.round(62 - Math.sin((x / 34) * Math.PI * 0.78) * 11);
      const ridge2 = ridge1 + 5;
      px(ctx, x, ridge1, 1, 1, wShade);
      if (x < 25) px(ctx, x, ridge2, 1, 1, wShade);
    }
    // 4) Single majestic gleaming golden arched leading wing-ridge + sapphire inlay gem at wrist bend!
    for (let x = 0; x <= 36; x++) {
      const archY = Math.round(60 - Math.sin((x / 36) * Math.PI * 0.80) * 14);
      px(ctx, x, archY - 1, 1, 1, goldHi);
      px(ctx, x, archY, 1, 2, goldMid);
      px(ctx, x, archY + 2, 1, 1, goldDark);
    }
    glowPx(14, 48, 3, 2, gemBright);

    // 13. [44,44, 28x28] Lush Alpha-Cutout Lower Secondary Wing (solid root + crisp fanned feather tips!)
    function drawLowerFeather(x0, y0, x1, y1, w) {
      const steps = 42;
      for (let i = 0; i <= steps; i++) {
        const t = i / steps;
        const fx = Math.round(x0 + (x1 - x0) * t);
        const fy = Math.round(y0 + (y1 - y0) * t);
        const r = w * (1.0 - t * 0.5);
        for (let dy = -Math.ceil(r); dy <= Math.ceil(r); dy++) {
          if (Math.abs(dy) <= r && fx >= 44 && fx < 72 && fy + dy >= 44 && fy + dy < 72) {
            const col = dy < -r * 0.2 ? wPure : (dy > r * 0.45 ? wDeep : wLight);
            if (isAscended && t > 0.76) glowPx(fx, fy + dy, 1, 1, gemMid);
            else px(ctx, fx, fy + dy, 1, 1, col);
          }
        }
      }
    }
    drawLowerFeather(45, 48, 56, 70, 2.7);
    drawLowerFeather(46, 48, 62, 67, 2.8);
    drawLowerFeather(47, 47, 67, 62, 2.7);
    drawLowerFeather(47, 46, 70, 55, 2.5);
    for (let i = 0; i < 20; i++) {
      px(ctx, 45 + i, 46 + Math.floor(i * 0.30), 2, 1, goldLight);
      px(ctx, 45 + i, 47 + Math.floor(i * 0.30), 2, 1, goldDark);
    }

    // 14. [72,0, 12x32] Valkyrie Lance Blade & Shaft (1:1 crisp weapon shading like Spirit.png sword!)
    px(ctx, 72, 0, 12, 32, wMid);
    px(ctx, 74, 0, 8, 32, wLight);
    px(ctx, 76, 0, 4, 32, wPure);
    px(ctx, 72, 0, 1, 32, wDeep);
    px(ctx, 83, 0, 1, 32, wDeep);
    // Crisp gold spiral rings & glowing central fuller groove
    for (let y = 4; y < 30; y += 7) {
      px(ctx, 72, y, 12, 1, goldDark);
      px(ctx, 73, y + 1, 10, 1, goldLight);
    }
    glowPx(77, 2, 2, 26, isAscended ? gemBright : goldHi);

    // 15. [84,0, 16x16] Alpha-Cutout Ornate Winged Lance Crossguard (sweeping pixel-art golden wings!)
    px(ctx, 90, 10, 4, 5, goldMid);
    px(ctx, 91, 11, 2, 3, goldHi);
    glowPx(91, 11, 2, 2, gemBright);
    // Left & Right sweeping golden wing-guards
    for (let i = 0; i < 6; i++) {
      px(ctx, 89 - i, 10 - i, 2, 3, goldLight);
      px(ctx, 89 - i, 12 - i, 1, 2, goldDark);
      px(ctx, 93 + i, 10 - i, 2, 3, goldLight);
      px(ctx, 94 + i, 12 - i, 1, 2, goldDark);
    }
    px(ctx, 84, 3, 2, 3, wPure);
    px(ctx, 98, 3, 2, 3, wPure);

    // 16. [100,0, 14x16] Winged Valkyrie Buckler Shield (1:1 crisp cutout kite shield!)
    for (let y = 0; y < 16; y++) {
      const shrink = y > 10 ? (y - 10) : (y < 2 ? 1 : 0);
      const x0 = 100 + shrink;
      const w = 14 - shrink * 2;
      px(ctx, x0, y, w, 1, goldMid);
      if (w > 2 && y > 0 && y < 15) {
        px(ctx, x0 + 1, y, w - 2, 1, wLight);
      }
    }
    px(ctx, 106, 2, 2, 12, goldLight);
    px(ctx, 102, 6, 10, 2, goldLight);
    glowPx(106, 6, 2, 2, gemBright);

    // 17. [72,48, 12x18] Flowing Alpha-Cutout Hair Curtain (tapered organic locks at bottom!)
    px(ctx, 72, 48, 12, 12, wMid);
    for (let x = 72; x < 84; x += 2) {
      px(ctx, x, 48, 1, 13, wLight);
      px(ctx, x + 1, 49, 1, 11, wShade);
    }
    px(ctx, 73, 60, 10, 2, wMid);
    px(ctx, 74, 62, 8, 2, wShade);
    px(ctx, 76, 64, 4, 2, wDeep);

    // 18. [86,48, 10x16] Alpha-Cutout Flowing Golden Celestial Sash / Shoulder Ribbon
    for (let y = 0; y < 16; y++) {
      const sx = 88 + Math.round(Math.sin(y * 0.45) * 1.5);
      px(ctx, sx, 48 + y, 3, 1, goldMid);
      px(ctx, sx + 1, 48 + y, 1, 1, goldHi);
      if (y > 12) glowPx(sx + 1, 48 + y, 1, 1, isAscended ? gemBright : goldHi);
    }

    // 19. [98,48, 8x8] Solid Gold Trim Block (1:1)
    px(ctx, 98, 48, 8, 8, goldMid);
    px(ctx, 98, 48, 8, 1, goldHi);
    px(ctx, 98, 55, 8, 1, goldDark);
    px(ctx, 100, 50, 4, 4, goldLight);

    return {
      basePng: baseCanvas.toDataURL('image/png'),
      glowPng: glowCanvas.toDataURL('image/png')
    };
  }

  const p1Atlases = paintValkyrieAtlasesV3(false);
  const p2Atlases = paintValkyrieAtlasesV3(true);
  const mainTex = new Texture({ name: 'remastered_valkyrie_queen.png' }).fromDataURL(p1Atlases.basePng).add(false);

  function saveDataUrl(dataUrl, outPath) {
    const b64 = dataUrl.replace(/^data:image\/png;base64,/, '');
    fs.writeFileSync(outPath, Buffer.from(b64, 'base64'));
  }

  saveDataUrl(p1Atlases.basePng, path.join(TEX_DIR, 'remastered_valkyrie_queen.png'));
  saveDataUrl(p1Atlases.glowPng, path.join(TEX_DIR, 'remastered_valkyrie_queen_glowmask.png'));
  saveDataUrl(p2Atlases.basePng, path.join(TEX_DIR, 'remastered_valkyrie_queen_ascended.png'));
  saveDataUrl(p2Atlases.glowPng, path.join(TEX_DIR, 'remastered_valkyrie_queen_ascended_glowmask.png'));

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
    const defaultUv = faceUvs.all || [26, 0, 36, 14];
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

  // Zero-thickness crisp alpha-cutout pixel-art card (rendered double-sided via entityCutoutNoCull!)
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

  function makeCardXZ(name, x0, z0, x1, z1, y, origin, rotation, group, uvRect) {
    return makeCube(name, [x0, y, z0], [x1, y, z1], origin, rotation, group, {
      up: uvRect, down: uvRect, north: null, south: null, east: null, west: null
    });
  }

  function makeCardZY(name, z0, y0, z1, y1, x, origin, rotation, group, uvRect, flipX) {
    const u0 = flipX ? uvRect[2] : uvRect[0];
    const u1 = flipX ? uvRect[0] : uvRect[2];
    const v0 = uvRect[1], v1 = uvRect[3];
    return makeCube(name, [x, y0, z0], [x, y1, z1], origin, rotation, group, {
      west: [u0, v0, u1, v1],
      east: [u1, v0, u0, v1],
      north: null, south: null, up: null, down: null
    });
  }

  const UV_FACE = [0, 0, 8, 8];
  const UV_HAIR = [8, 0, 16, 8];
  const UV_CUIRASS = [16, 0, 26, 14];
  const UV_ARMOR = [26, 0, 36, 14];
  const UV_LEG = [36, 0, 40, 14];
  const UV_PAULDRON = [44, 0, 50, 6];
  const UV_ARM_UP = [44, 6, 48, 12];
  const UV_ARM_LOW = [44, 12, 48, 18];
  const UV_CLOAK = [52, 0, 62, 16];
  const UV_CROWN_CARD = [0, 16, 14, 24];
  const UV_EAR_WING = [14, 16, 28, 26];
  const UV_HALO_CARD = [28, 16, 42, 30];
  const UV_WING_MAIN = [0, 44, 44, 84];
  const UV_WING_LOW = [44, 44, 72, 72];
  const UV_LANCE = [72, 0, 84, 32];
  const UV_LANCE_GUARD = [84, 0, 100, 16];
  const UV_BUCKLER = [100, 0, 114, 16];
  const UV_HAIR_CURTAIN = [72, 48, 84, 66];
  const UV_RIBBON = [86, 48, 96, 64];
  const UV_GOLD = [98, 48, 106, 56];

  // --- Graceful Heroic 1:1-Pixel-Density Valkyrie Queen (~38 units = ~2.38 blocks tall!) ---
  const root = makeGroup('root', [0, 0, 0], null);
  const body = makeGroup('body', [0, 16, 0], root);

  // 1. Clean 1:1 Sculpted Greaves + Delicate Cutout Ankle Wing-Spurs
  const legL = makeGroup('leg_left', [-2.2, 14, 0], body);
  makeCube('leg_l_mesh', [-4.2, 0, -2.0], [-0.2, 14, 2.0], [-2.2, 14, 0], [0, 0, 0], legL, { all: UV_LEG });
  makeCardZY('leg_l_spur', 1.5, 0.5, 6.5, 5.0, -4.3, [-4.3, 2.5, 2.0], [10, -14, 0], legL, UV_EAR_WING, false);

  const legR = makeGroup('leg_right', [2.2, 14, 0], body);
  makeCube('leg_r_mesh', [0.2, 0, -2.0], [4.2, 14, 2.0], [2.2, 14, 0], [0, 0, 0], legR, { all: UV_LEG });
  makeCardZY('leg_r_spur', 1.5, 0.5, 6.5, 5.0, 4.3, [4.3, 2.5, 2.0], [10, 14, 0], legR, UV_EAR_WING, false);

  // 2. Bold Royal Armored Torso + Scalloped Cutout Tabard, Hip Tassets & Flowing 2-Tier Cloak
  const torso = makeGroup('torso', [0, 14, 0], body);
  makeCube('chest_body', [-4.6, 14, -2.5], [4.6, 28, 2.5], [0, 21, 0], [0, 0, 0], torso, {
    north: UV_CUIRASS, south: UV_ARMOR, east: UV_ARMOR, west: UV_ARMOR, up: UV_ARMOR, down: UV_ARMOR
  });
  // Raised gilded breastplate relief & bold royal waist belt (clean Spirit.png-style armor depth!)
  makeCube('chest_armor_plate', [-4.9, 20.5, -2.9], [4.9, 27.2, 2.8], [0, 24, 0], [0, 0, 0], torso, {
    north: [16, 2, 26, 9], south: [26, 2, 36, 9], all: UV_ARMOR
  });
  makeCube('royal_belt', [-4.8, 15.0, -2.8], [4.8, 17.5, 2.8], [0, 16.2, 0], [0, 0, 0], torso, {
    north: [16, 9, 26, 12], south: [26, 9, 36, 12], all: UV_GOLD
  });

  // Alpha-Cutout Scalloped Front Tabard (flares gently FORWARD -Z with +X) + Side Hip Tassets
  const skirtFront = makeGroup('skirt_front', [0, 15.5, -2.6], torso);
  makeCardXY('tabard_front', -4.2, 4.0, 4.2, 15.5, -2.75, [0, 15.5, -2.6], [6, 0, 0], skirtFront, UV_CLOAK, false);
  const tassetL = makeGroup('tasset_left', [-4.8, 16.0, 0], torso);
  makeCardZY('tasset_l_card', -2.6, 7.5, 2.6, 16.0, -4.9, [-4.8, 16.0, 0], [0, 0, -14], tassetL, UV_CLOAK, false);
  const tassetR = makeGroup('tasset_right', [4.8, 16.0, 0], torso);
  makeCardZY('tasset_r_card', -2.6, 7.5, 2.6, 16.0, 4.9, [4.8, 16.0, 0], [0, 0, 14], tassetR, UV_CLOAK, false);

  // Flowing 2-Tier Scalloped Alpha-Cutout Royal Cape (billows gracefully BACKWARD +Z with -X!)
  const cape = makeGroup('cape', [0, 27.2, 3.1], torso);
  makeCardXY('cape_upper', -5.4, 15.8, 5.4, 27.4, 3.1, [0, 27.2, 3.1], [-6, 0, 0], cape, [52, 0, 62, 10], false);
  const capeLower = makeGroup('cape_lower', [0, 16.0, 4.3], cape);
  makeCardXY('cape_low', -6.2, 4.0, 6.2, 16.4, 4.3, [0, 16.0, 4.3], [-8, 0, 0], capeLower, UV_CLOAK, false);

  // 3. Clean 1:1 Head + Cutout Flowing Hair Curtain + Ornate Cutout 5-Point Crown, Ear-Wings & Radiant Circular Halo!
  const head = makeGroup('head', [0, 28, 0], torso);
  makeCube('head_base', [-4.0, 28, -4.0], [4.0, 36.0, 4.0], [0, 28, 0], [0, 0, 0], head, {
    north: UV_FACE, south: UV_HAIR, east: UV_HAIR, west: UV_HAIR, up: UV_HAIR, down: UV_HAIR
  });
  // Crisp alpha-cutout flowing silver hair curtain sweeping gently BACKWARD (+Z via -X) + cheek locks
  const hairBack = makeGroup('hair_back', [0, 35.5, 4.05], head);
  makeCardXY('hair_curtain', -4.8, 19.5, 4.8, 35.8, 4.1, [0, 35.5, 4.05], [-6, 0, 0], hairBack, UV_HAIR_CURTAIN, false);
  makeCardZY('hair_lock_l', -4.1, 24.5, -1.2, 35.5, -4.15, [-4.1, 35.0, -2.5], [-4, 0, 4], head, UV_HAIR_CURTAIN, false);
  makeCardZY('hair_lock_r', -4.1, 24.5, -1.2, 35.5, 4.15, [4.1, 35.0, -2.5], [-4, 0, -4], head, UV_HAIR_CURTAIN, false);

  // Ornate Alpha-Cutout Golden Valkyrie Tiara + Sweeping Delicate Pixel-Art Temple Wings (Aether Dragon filigree style!)
  makeCardXY('crown_front', -5.8, 34.4, 5.8, 40.8, -4.25, [0, 35.5, -4.2], [-8, 0, 0], head, UV_CROWN_CARD, false);
  makeCardZY('ear_wing_l', -1.0, 32.5, 10.5, 40.8, -4.3, [-4.2, 35.0, 0.0], [10, -22, -10], head, UV_EAR_WING, false);
  makeCardZY('ear_wing_r', -1.0, 32.5, 10.5, 40.8, 4.3, [4.2, 35.0, 0.0], [10, 22, 10], head, UV_EAR_WING, false);

  // Radiant True Circular Pixel-Art Celestial Halo floating cleanly above her crown!
  const halo = makeGroup('halo', [0, 41.2, 0.5], head);
  makeCardXZ('halo_disc', -6.8, -6.3, 6.8, 7.3, 41.2, [0, 41.2, 0.5], [0, 0, 0], halo, UV_HALO_CARD);

  // 4. BREATHTAKING SCULPTED ALPHA-CUTOUT ANGELIC WINGS (lush single arched golden crest + full sculpted plumage!)
  const wingLU = makeGroup('wing_left_upper', [-2.2, 26.0, 2.9], torso, [6, 24, 0]);
  makeCube('wing_l_joint', [-6.2, 25.0, 2.5], [-2.0, 27.4, 3.8], [-2.2, 26.0, 2.9], [0, 0, -16], wingLU, { all: UV_GOLD });
  makeCardXY('wing_l_primary', -42.0, 11.0, -2.0, 48.0, 3.3, [-2.2, 26.0, 3.3], [0, 0, 0], wingLU, UV_WING_MAIN, true);

  const wingRU = makeGroup('wing_right_upper', [2.2, 26.0, 2.9], torso, [6, -24, 0]);
  makeCube('wing_r_joint', [2.0, 25.0, 2.5], [6.2, 27.4, 3.8], [2.2, 26.0, 2.9], [0, 0, 16], wingRU, { all: UV_GOLD });
  makeCardXY('wing_r_primary', 2.0, 11.0, 42.0, 48.0, 3.3, [2.2, 26.0, 3.3], [0, 0, 0], wingRU, UV_WING_MAIN, false);

  // Graceful Lower Seraphim Feather Pair sweeping down behind cloak!
  const wingLL = makeGroup('wing_left_lower', [-2.0, 21.5, 3.3], torso, [10, 18, 0]);
  makeCardXY('wing_l_low', -25.0, 1.5, -1.5, 25.0, 3.5, [-2.0, 21.5, 3.5], [0, 0, 0], wingLL, UV_WING_LOW, true);

  const wingRL = makeGroup('wing_right_lower', [2.0, 21.5, 3.3], torso, [10, -18, 0]);
  makeCardXY('wing_r_low', 1.5, 1.5, 25.0, 25.0, 3.5, [2.0, 21.5, 3.5], [0, 0, 0], wingRL, UV_WING_LOW, false);

  // 5. Bold Curved Pauldrons + Floating Golden Ribbons + Articulated Arms + Kite Buckler + Iconic 1:1 Valkyrie Lance!
  const armL = makeGroup('arm_left', [-6.4, 26.0, 0], torso);
  makeCube('pauldron_l', [-9.2, 24.2, -2.8], [-4.4, 28.4, 2.8], [-6.4, 26.0, 0], [0, 0, 12], armL, { all: UV_PAULDRON });
  makeCardXY('ribbon_l', -11.8, 12.0, -5.8, 25.0, 1.5, [-8.8, 24.5, 1.5], [-10, 14, -10], armL, UV_RIBBON, false);
  makeCube('arm_l_upper', [-8.0, 20.0, -1.7], [-4.8, 26.0, 1.7], [-6.4, 26.0, 0], [0, 0, 0], armL, { all: UV_ARM_UP });
  const forearmL = makeGroup('forearm_left', [-6.4, 20.0, 0], armL);
  makeCube('arm_l_low', [-8.2, 13.5, -1.9], [-4.6, 20.4, 1.9], [-6.4, 20.0, 0], [8, 0, 0], forearmL, { all: UV_ARM_LOW });
  // Crisp Alpha-Cutout Winged Kite Buckler mounted on Left Forearm!
  const buckler = makeGroup('buckler', [-8.5, 17.0, 0], forearmL);
  makeCardZY('buckler_face', -5.5, 10.5, 5.5, 23.5, -8.7, [-8.7, 17.0, 0], [0, 0, 0], buckler, UV_BUCKLER, false);
  makeCube('buckler_grip', [-8.6, 15.0, -1.5], [-7.9, 19.0, 1.5], [-8.4, 17.0, 0], [0, 0, 0], buckler, { all: UV_GOLD });

  const armR = makeGroup('arm_right', [6.4, 26.0, 0], torso);
  makeCube('pauldron_r', [4.4, 24.2, -2.8], [9.2, 28.4, 2.8], [6.4, 26.0, 0], [0, 0, -12], armR, { all: UV_PAULDRON });
  makeCardXY('ribbon_r', 5.8, 12.0, 11.8, 25.0, 1.5, [8.8, 24.5, 1.5], [-10, -14, 10], armR, UV_RIBBON, true);
  makeCube('arm_r_upper', [4.8, 20.0, -1.7], [8.0, 26.0, 1.7], [6.4, 26.0, 0], [0, 0, 0], armR, { all: UV_ARM_UP });
  const forearmR = makeGroup('forearm_right', [6.4, 20.0, 0], armR);
  makeCube('arm_r_low', [4.6, 13.5, -1.9], [8.2, 20.4, 1.9], [6.4, 20.0, 0], [8, 0, 0], forearmR, { all: UV_ARM_LOW });

  // Iconic Bold 1:1 Valkyrie Lance pointing FORWARD (-Z) with Sweeping Cutout Golden Wing-Guard!
  const lance = makeGroup('lance', [6.4, 15.0, -1.5], forearmR, [-82, 0, 0]);
  makeCube('lance_pommel', [5.6, 7.5, -2.3], [7.2, 9.8, -0.7], [6.4, 15.0, -1.5], [0, 0, 0], lance, { all: UV_GOLD });
  makeCube('lance_grip', [5.9, 9.8, -2.0], [6.9, 15.5, -1.0], [6.4, 15.0, -1.5], [0, 0, 0], lance, { all: UV_ARMOR });
  // Crossed Alpha-Cutout Sweeping Golden Winged Crossguard (reads vividly from every angle!)
  makeCardXY('lance_guard_xy', -1.2, 13.5, 14.0, 28.5, -1.5, [6.4, 15.0, -1.5], [0, 0, 0], lance, UV_LANCE_GUARD, false);
  makeCardZY('lance_guard_zy', -9.1, 13.5, 6.1, 28.5, 6.4, [6.4, 15.0, -1.5], [0, 0, 0], lance, UV_LANCE_GUARD, false);
  // Sleek 3-tier tapered white-silver lance blade (clean 1:1 Spirit.png sword blade aesthetic!)
  makeCube('lance_blade_1', [5.1, 16.5, -2.8], [7.7, 26.5, -0.2], [6.4, 15.0, -1.5], [0, 0, 0], lance, { all: [72, 16, 84, 32] });
  makeCube('lance_blade_2', [5.5, 26.5, -2.4], [7.3, 37.5, -0.6], [6.4, 15.0, -1.5], [0, 0, 0], lance, { all: [72, 6, 84, 20] });
  makeCube('lance_blade_tip', [5.9, 37.5, -2.0], [6.9, 46.5, -1.0], [6.4, 15.0, -1.5], [0, 0, 0], lance, { all: [72, 0, 84, 10] });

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

  // --- All 10 Fluid, Organic Multi-Bone Animations (Frame-Synced to Java Action Ticks!) ---
  // Verified Blockbench Signs:
  //   Downward limbs (arms/forearms/legs) FORWARD (-Z) = +X, BACKWARD (+Z) = -X;
  //   Upward parts (body/torso/head) lean FORWARD (-Z) = -X, BACKWARD (+Z) = +X;
  //   Cape/Hair/Skirt trail BACKWARD (+Z) = -X, flare FORWARD (-Z) = +X;
  //   Left wing (-X) sweeps BACK (+Z) = +Y, lifts UP (+Y) = -Z (Right wing opposite);
  //   Lance rest is [-82,0,0] (+Y -> -Z), so forward arm (+86) + lance (-82) = crisp horizontal thrust!

  // 1. IDLE (2.8s loop): Graceful angelic levitation, 4-wing staggered seraphim beats, poised floating legs & living cloth!
  addAnim('idle', 'loop', 2.8, {
    body: {
      position: [[0, 0, 1.2, 0], [0.7, 0, 2.6, 0.3], [1.4, 0, 3.6, 0], [2.1, 0, 2.2, -0.3], [2.8, 0, 1.2, 0]],
      rotation: [[0, -2, 0, -1.5], [1.4, 1.5, 0, 1.5], [2.8, -2, 0, -1.5]]
    },
    torso: {
      rotation: [[0, 1.5, -2.5, 0], [0.7, 0, 0, 1.2], [1.4, -2.0, 2.5, 0], [2.1, 0, 0, -1.2], [2.8, 1.5, -2.5, 0]]
    },
    head: {
      rotation: [[0, -1.5, 2.5, 1.2], [1.4, 2.0, -2.5, -1.2], [2.8, -1.5, 2.5, 1.2]]
    },
    wing_left_upper: {
      rotation: [[0, -3, 2, -6], [0.7, 1, 14, 3], [1.4, 3, 22, 7], [2.1, 0, 10, -2], [2.8, -3, 2, -6]]
    },
    wing_right_upper: {
      rotation: [[0, -3, -2, 6], [0.7, 1, -14, -3], [1.4, 3, -22, -7], [2.1, 0, -10, 2], [2.8, -3, -2, 6]]
    },
    // Lower seraphim wings lag 0.35s behind upper wings for silky overlapping follow-through!
    wing_left_lower: {
      rotation: [[0, -2, 6, -2], [0.35, -3, 2, -5], [1.05, 2, 16, 4], [1.75, 3, 20, 6], [2.45, 0, 10, 0], [2.8, -2, 6, -2]]
    },
    wing_right_lower: {
      rotation: [[0, -2, -6, 2], [0.35, -3, -2, 5], [1.05, 2, -16, -4], [1.75, 3, -20, -6], [2.45, 0, -10, 0], [2.8, -2, -6, 2]]
    },
    halo: { rotation: [[0, 0, 0, 0, 'linear'], [2.8, 0, 360, 0, 'linear']] },
    arm_right: {
      rotation: [[0, 18, 4, 8], [0.7, 15, 2, 11], [1.4, 11, -2, 13], [2.1, 15, 1, 10], [2.8, 18, 4, 8]]
    },
    forearm_right: {
      rotation: [[0, 10, 0, 0], [1.4, 16, 0, 0], [2.8, 10, 0, 0]]
    },
    lance: {
      rotation: [[0, -22, 0, 0], [1.4, -20, 0, 0], [2.8, -22, 0, 0]]
    },
    arm_left: {
      rotation: [[0, 18, -6, -8], [0.7, 14, -8, -11], [1.4, 12, -4, -12], [2.1, 16, -5, -10], [2.8, 18, -6, -8]]
    },
    forearm_left: {
      rotation: [[0, 16, -8, 0], [1.4, 22, -12, 0], [2.8, 16, -8, 0]]
    },
    // Graceful hovering angelic leg drift (never stiff vertical sticks!)
    leg_left: {
      rotation: [[0, 10, 0, -3], [1.4, 16, 0, -5], [2.8, 10, 0, -3]]
    },
    leg_right: {
      rotation: [[0, -12, 0, 3], [1.4, -6, 0, 5], [2.8, -12, 0, 3]]
    },
    cape: {
      rotation: [[0, -8, 0, 0], [0.7, -14, 0, 1.5], [1.4, -18, 0, 0], [2.1, -12, 0, -1.5], [2.8, -8, 0, 0]]
    },
    cape_lower: {
      rotation: [[0, -12, 0, 0], [0.4, -8, 0, 0], [1.1, -18, 0, 2], [1.8, -24, 0, 0], [2.5, -15, 0, -2], [2.8, -12, 0, 0]]
    },
    hair_back: {
      rotation: [[0, -6, 0, 0], [0.5, -12, 0, 2], [1.4, -16, 0, 0], [2.2, -10, 0, -2], [2.8, -6, 0, 0]]
    },
    skirt_front: {
      rotation: [[0, 3, 0, 0], [1.4, 8, 0, 0], [2.8, 3, 0, 0]]
    },
    tasset_left: { rotation: [[0, 0, 0, -3], [1.4, 0, 0, -8], [2.8, 0, 0, -3]] },
    tasset_right: { rotation: [[0, 0, 0, 3], [1.4, 0, 0, 8], [2.8, 0, 0, 3]] }
  });

  // 2. WALK (1.2s loop): Sweeping Valkyrie Aerial Glide with deep rhythmic wingbeats, leaning torso & trailing cloak!
  addAnim('walk', 'loop', 1.2, {
    body: {
      position: [[0, 0, 1.8, 0], [0.3, 0, 3.6, 0], [0.6, 0, 2.2, 0], [0.9, 0, 3.8, 0], [1.2, 0, 1.8, 0]],
      rotation: [[0, -11, 0, -2.5], [0.6, -14, 0, 2.5], [1.2, -11, 0, -2.5]]
    },
    torso: {
      rotation: [[0, -4, -5, 0], [0.6, -2, 5, 0], [1.2, -4, -5, 0]]
    },
    // Head tilts slightly up (+X) to keep eyes locked forward while body leans into glide!
    head: {
      rotation: [[0, 11, 4, 1.5], [0.6, 13, -4, -1.5], [1.2, 11, 4, 1.5]]
    },
    leg_left: {
      rotation: [[0, 14, 0, -3], [0.6, -16, 0, -2], [1.2, 14, 0, -3]]
    },
    leg_right: {
      rotation: [[0, -24, 0, 3], [0.6, 6, 0, 2], [1.2, -24, 0, 3]]
    },
    wing_left_upper: {
      rotation: [[0, -4, 4, -12], [0.35, 6, 30, 8], [0.65, 2, 24, 4], [0.95, -6, 8, -10], [1.2, -4, 4, -12]]
    },
    wing_right_upper: {
      rotation: [[0, -4, -4, 12], [0.35, 6, -30, -8], [0.65, 2, -24, -4], [0.95, -6, -8, 10], [1.2, -4, -4, 12]]
    },
    wing_left_lower: {
      rotation: [[0, 0, 12, -4], [0.2, -4, 4, -10], [0.55, 6, 28, 7], [0.9, 2, 20, 2], [1.2, 0, 12, -4]]
    },
    wing_right_lower: {
      rotation: [[0, 0, -12, 4], [0.2, -4, -4, 10], [0.55, 6, -28, -7], [0.9, 2, -20, -2], [1.2, 0, -12, 4]]
    },
    halo: { rotation: [[0, 0, 0, 0, 'linear'], [1.2, 0, 360, 0, 'linear']] },
    arm_right: {
      rotation: [[0, 24, 6, 10], [0.6, 16, 2, 14], [1.2, 24, 6, 10]]
    },
    forearm_right: {
      rotation: [[0, 14, 0, 0], [0.6, 20, 0, 0], [1.2, 14, 0, 0]]
    },
    lance: {
      rotation: [[0, -32, 0, 0], [0.6, -28, 0, 0], [1.2, -32, 0, 0]]
    },
    arm_left: {
      rotation: [[0, 28, -14, -6], [0.6, 34, -18, -10], [1.2, 28, -14, -6]]
    },
    forearm_left: {
      rotation: [[0, 24, -14, 0], [0.6, 28, -16, 0], [1.2, 24, -14, 0]]
    },
    cape: {
      rotation: [[0, -24, 0, 0], [0.6, -34, 0, 0], [1.2, -24, 0, 0]]
    },
    cape_lower: {
      rotation: [[0, -30, 0, 0], [0.3, -24, 0, 0], [0.85, -40, 0, 0], [1.2, -30, 0, 0]]
    },
    hair_back: {
      rotation: [[0, -18, 0, 0], [0.6, -26, 0, 0], [1.2, -18, 0, 0]]
    },
    skirt_front: {
      rotation: [[0, -6, 0, 0], [0.6, -12, 0, 0], [1.2, -6, 0, 0]]
    },
    tasset_left: { rotation: [[0, -10, 0, -6], [0.6, -16, 0, -10], [1.2, -10, 0, -6]] },
    tasset_right: { rotation: [[0, -10, 0, 6], [0.6, -16, 0, 10], [1.2, -10, 0, 6]] }
  });

  // 3. LANCE COMBO (2.30s — EXACTLY synced to 46 ticks: Hit 1 @ 0.50s, Hit 2 @ 0.90s, Finisher Thrust @ 1.30s, Flourish @ 1.30..2.30s!)
  addAnim('lance_combo', 'hold', 2.3, {
    body: {
      position: [[0, 0, 1.2, 0], [0.38, 0, 0.8, 3.0], [0.52, 0, 1.8, -2.5], [0.78, 0, 2.5, 1.5], [0.92, 0, 4.5, -2.0], [1.14, 0, 1.5, 4.0], [1.30, 0, 2.0, -6.5], [1.55, 0, 2.2, -4.5], [2.0, 0, 1.6, -1.0], [2.3, 0, 1.2, 0]],
      rotation: [[0, 0, 0, 0], [0.38, 6, 0, 4], [0.52, -8, 0, -5], [0.78, 4, 0, 3], [0.92, -6, 0, -4], [1.14, 8, 0, 2], [1.30, -14, 0, 0], [1.60, -8, 0, 0], [2.3, 0, 0, 0]]
    },
    torso: {
      rotation: [[0, 0, 0, 0], [0.38, 6, 36, 0], [0.52, -10, -40, 0], [0.78, 8, 28, 0], [0.92, -6, -34, 0], [1.14, 6, 32, 0], [1.30, -12, -20, 0], [1.65, -4, -10, 0], [2.3, 0, 0, 0]]
    },
    head: {
      // Counter-rotates to keep fierce eyes locked on opponent throughout torso whips!
      rotation: [[0, 0, 0, 0], [0.38, -4, -26, 0], [0.52, 12, 32, 0], [0.78, -4, -20, 0], [0.92, 8, 26, 0], [1.14, -4, -24, 0], [1.30, 16, 16, 0], [1.75, 4, 6, 0], [2.3, 0, 0, 0]]
    },
    arm_right: {
      rotation: [
        [0, 18, 4, 8],
        [0.36, 46, 26, 34],    // Coil back for horizontal sweep
        [0.52, 74, -38, -26],  // Hit 1: Snappy horizontal slash across!
        [0.76, 36, 20, 24],    // Dip low to coil upward arc
        [0.92, 114, -18, 12],  // Hit 2: Rising skyward diagonal slash!
        [1.14, 34, 16, 20],    // Chamber lance close at hip
        [1.30, 88, -6, 2],     // Hit 3: Full-extension piercing thrust!
        [1.52, 84, -4, 4],     // Impact follow-through hold
        [1.92, 36, 12, 16],    // Graceful wrist-draw flourish
        [2.3, 18, 4, 8]
      ]
    },
    forearm_right: {
      rotation: [[0, 10, 0, 0], [0.36, 26, 0, 0], [0.52, 8, 0, 0], [0.76, 30, 0, 0], [0.92, 10, 0, 0], [1.14, 38, 0, 0], [1.30, 0, 0, 0], [1.55, 6, 0, 0], [1.95, 22, 0, 0], [2.3, 10, 0, 0]]
    },
    lance: {
      rotation: [
        [0, -22, 0, 0],
        [0.36, -54, 14, 0],
        [0.52, -74, -24, 0],   // Sweeps horizontally across!
        [0.76, -52, 10, 0],
        [0.92, -88, -12, 0],   // Angles cleanly up-forward!
        [1.14, -66, 0, 0],
        [1.30, -84, 0, 0],     // DEAD HORIZONTAL FORWARD PIERCE!
        [1.55, -80, 0, 0],
        [1.95, -48, 8, 0],
        [2.3, -22, 0, 0]
      ]
    },
    arm_left: {
      rotation: [[0, 18, -6, -8], [0.38, 42, -20, 6], [0.52, 12, 18, -24], [0.78, 38, -16, 4], [0.92, 16, 14, -22], [1.14, 46, -24, 10], [1.30, 14, 16, -26], [1.75, 24, -4, -12], [2.3, 18, -6, -8]]
    },
    forearm_left: {
      rotation: [[0, 16, -8, 0], [0.38, 28, -14, 0], [0.52, 12, 0, 0], [1.14, 30, -16, 0], [1.30, 10, 0, 0], [2.3, 16, -8, 0]]
    },
    leg_left: {
      rotation: [[0, 10, 0, -3], [0.52, 26, 0, -6], [0.92, 14, 0, -4], [1.30, 34, 0, -6], [1.75, 18, 0, -4], [2.3, 10, 0, -3]]
    },
    leg_right: {
      rotation: [[0, -12, 0, 3], [0.52, -24, 0, 6], [0.92, -16, 0, 4], [1.30, -34, 0, 6], [1.75, -18, 0, 4], [2.3, -12, 0, 3]]
    },
    wing_left_upper: {
      rotation: [[0, -3, 2, -6], [0.38, -4, -6, -12], [0.52, 6, 26, 4], [0.92, -6, 18, -14], [1.14, -4, 4, -10], [1.30, 8, 34, 4], [1.75, 2, 16, -4], [2.3, -3, 2, -6]]
    },
    wing_right_upper: {
      rotation: [[0, -3, -2, 6], [0.38, -4, 6, 12], [0.52, 6, -26, -4], [0.92, -6, -18, 14], [1.14, -4, -4, 10], [1.30, 8, -34, -4], [1.75, 2, -16, 4], [2.3, -3, -2, 6]]
    },
    wing_left_lower: {
      rotation: [[0, -2, 6, -2], [0.55, 6, 22, 4], [0.98, -4, 14, -8], [1.38, 8, 30, 4], [2.3, -2, 6, -2]]
    },
    wing_right_lower: {
      rotation: [[0, -2, -6, 2], [0.55, 6, -22, -4], [0.98, -4, -14, 8], [1.38, 8, -30, -4], [2.3, -2, -6, 2]]
    },
    cape: {
      rotation: [[0, -8, 0, 0], [0.52, -28, 12, 0], [0.92, -24, -10, 0], [1.30, -36, 0, 0], [1.80, -18, 0, 0], [2.3, -8, 0, 0]]
    },
    cape_lower: {
      rotation: [[0, -12, 0, 0], [0.60, -36, 16, 0], [1.00, -30, -12, 0], [1.42, -44, 0, 0], [1.95, -22, 0, 0], [2.3, -12, 0, 0]]
    },
    hair_back: {
      rotation: [[0, -6, 0, 0], [0.55, -22, 10, 0], [1.35, -30, 0, 0], [2.3, -6, 0, 0]]
    }
  });

  // 4. BLINK SLASH (1.80s — EXACTLY synced to 36 ticks: Cocoon Gather 0..0.55s, Blink @ 0.60s, Wing-Burst Cross-Slash @ 0.80s, Settle @ 0.80..1.80s!)
  addAnim('blink_slash', 'hold', 1.8, {
    body: {
      position: [[0, 0, 1.2, 0], [0.35, 0, -2.0, 2.5], [0.58, 0, 3.0, 4.0], [0.80, 0, 1.5, -5.5], [1.15, 0, 2.2, -2.5], [1.8, 0, 1.2, 0]],
      rotation: [[0, 0, 0, 0], [0.40, -12, 0, 0], [0.62, 6, 0, 6], [0.80, -14, 0, -8], [1.25, -4, 0, 0], [1.8, 0, 0, 0]]
    },
    torso: {
      rotation: [[0, 0, 0, 0], [0.55, -6, 44, 0], [0.80, -12, -52, 0], [1.15, -4, -22, 0], [1.8, 0, 0, 0]]
    },
    head: {
      rotation: [[0, 0, 0, 0], [0.55, 8, -34, 0], [0.80, 16, 40, 0], [1.25, 4, 14, 0], [1.8, 0, 0, 0]]
    },
    arm_right: {
      rotation: [[0, 18, 4, 8], [0.55, 76, 30, 32], [0.80, 72, -46, -28], [1.18, 42, -20, -10], [1.8, 18, 4, 8]]
    },
    forearm_right: {
      rotation: [[0, 10, 0, 0], [0.55, 32, 0, 0], [0.80, 6, 0, 0], [1.25, 18, 0, 0], [1.8, 10, 0, 0]]
    },
    lance: {
      rotation: [[0, -22, 0, 0], [0.55, -72, 16, 0], [0.80, -76, -26, 0], [1.25, -48, -8, 0], [1.8, -22, 0, 0]]
    },
    arm_left: {
      rotation: [[0, 18, -6, -8], [0.45, 58, -32, 16], [0.80, 10, 22, -30], [1.30, 24, -6, -12], [1.8, 18, -6, -8]]
    },
    wing_left_upper: {
      // Wraps forward in feather cocoon before blink, then BURSTS dramatically back on slash!
      rotation: [[0, -3, 2, -6], [0.45, 6, -18, 8], [0.65, -8, 10, -16], [0.82, 10, 38, 6], [1.30, 0, 14, -4], [1.8, -3, 2, -6]]
    },
    wing_right_upper: {
      rotation: [[0, -3, -2, 6], [0.45, 6, 18, -8], [0.65, -8, -10, 16], [0.82, 10, -38, -6], [1.30, 0, -14, 4], [1.8, -3, -2, 6]]
    },
    wing_left_lower: {
      rotation: [[0, -2, 6, -2], [0.48, 6, -12, 6], [0.88, 10, 34, 6], [1.8, -2, 6, -2]]
    },
    wing_right_lower: {
      rotation: [[0, -2, -6, 2], [0.48, 6, 12, -6], [0.88, 10, -34, -6], [1.8, -2, -6, 2]]
    },
    leg_left: { rotation: [[0, 10, 0, -3], [0.45, 28, 0, -6], [0.80, 32, 0, -8], [1.8, 10, 0, -3]] },
    leg_right: { rotation: [[0, -12, 0, 3], [0.45, -24, 0, 6], [0.80, -30, 0, 8], [1.8, -12, 0, 3]] },
    cape: { rotation: [[0, -8, 0, 0], [0.45, -14, 0, 0], [0.82, -38, 18, 0], [1.35, -20, 6, 0], [1.8, -8, 0, 0]] },
    cape_lower: { rotation: [[0, -12, 0, 0], [0.90, -46, 22, 0], [1.45, -24, 8, 0], [1.8, -12, 0, 0]] },
    hair_back: { rotation: [[0, -6, 0, 0], [0.85, -30, 14, 0], [1.8, -6, 0, 0]] }
  });

  // 5. HONOR GUARD (1.6s loop): Vigilant breathing martial shield stance (NO frozen single keyframes!)
  addAnim('honor_guard', 'loop', 1.6, {
    body: {
      position: [[0, 0, 0.2, 0], [0.8, 0, 1.4, 0.4], [1.6, 0, 0.2, 0]],
      rotation: [[0, -4, 0, 0], [0.8, -6, 0, 0], [1.6, -4, 0, 0]]
    },
    torso: {
      rotation: [[0, -4, 22, 0], [0.8, -6, 26, 0], [1.6, -4, 22, 0]]
    },
    head: {
      rotation: [[0, 6, -18, 0], [0.8, 8, -22, 0], [1.6, 6, -18, 0]]
    },
    arm_left: {
      rotation: [[0, 68, -36, 18], [0.8, 72, -38, 20], [1.6, 68, -36, 18]]
    },
    forearm_left: {
      rotation: [[0, 26, -24, 0], [0.8, 30, -26, 0], [1.6, 26, -24, 0]]
    },
    arm_right: {
      rotation: [[0, 48, 24, -14], [0.8, 44, 26, -18], [1.6, 48, 24, -14]]
    },
    forearm_right: {
      rotation: [[0, 20, 0, 0], [0.8, 24, 0, 0], [1.6, 20, 0, 0]]
    },
    lance: {
      rotation: [[0, -28, 0, 0], [0.8, -26, 0, 0], [1.6, -28, 0, 0]]
    },
    leg_left: { rotation: [[0, 18, 0, -4], [0.8, 22, 0, -5], [1.6, 18, 0, -4]] },
    leg_right: { rotation: [[0, -18, 0, 4], [0.8, -22, 0, 5], [1.6, -18, 0, 4]] },
    wing_left_upper: {
      rotation: [[0, 4, -12, 2], [0.8, 2, -6, -4], [1.6, 4, -12, 2]]
    },
    wing_right_upper: {
      rotation: [[0, 4, 12, -2], [0.8, 2, 6, 4], [1.6, 4, 12, -2]]
    },
    wing_left_lower: {
      rotation: [[0, 4, -8, 2], [0.8, 2, -2, -2], [1.6, 4, -8, 2]]
    },
    wing_right_lower: {
      rotation: [[0, 4, 8, -2], [0.8, 2, 2, 2], [1.6, 4, 8, -2]]
    },
    cape: { rotation: [[0, -10, 0, 0], [0.8, -16, 0, 0], [1.6, -10, 0, 0]] },
    cape_lower: { rotation: [[0, -14, 0, 0], [0.8, -22, 0, 0], [1.6, -14, 0, 0]] },
    hair_back: { rotation: [[0, -8, 0, 0], [0.8, -14, 0, 0], [1.6, -8, 0, 0]] }
  });

  // 6. CAST ORBS (2.10s — EXACTLY synced to 42 ticks: Ascend 0..0.80s, 3 Lightning Pulses @ 0.90 / 1.10 / 1.30s, Descent 1.40..2.10s!)
  addAnim('cast_orbs', 'hold', 2.1, {
    body: {
      position: [[0, 0, 1.2, 0], [0.45, 0, 5.5, 0], [0.85, 0, 7.8, 0], [1.35, 0, 7.2, 0], [1.75, 0, 3.2, 0], [2.1, 0, 1.2, 0]],
      rotation: [[0, 0, 0, 0], [0.75, 8, 0, 0], [0.95, 2, 0, 0], [1.35, 6, 0, 0], [2.1, 0, 0, 0]]
    },
    torso: {
      rotation: [[0, 0, 0, 0], [0.75, 6, -14, 0], [0.95, -4, 10, 0], [1.15, 2, -8, 0], [1.35, -4, 12, 0], [2.1, 0, 0, 0]]
    },
    head: {
      rotation: [[0, 0, 0, 0], [0.75, 10, 10, 0], [1.35, 6, -8, 0], [2.1, 0, 0, 0]]
    },
    arm_left: {
      // Smoothly raises skyward and pulses forward on each of the 3 orb casts!
      rotation: [[0, 18, -6, -8], [0.55, 118, -10, -24], [0.82, 146, -8, -20], [0.94, 112, 4, -14], [1.06, 144, -8, -20], [1.18, 110, 4, -14], [1.32, 138, -6, -18], [1.70, 62, -8, -14], [2.1, 18, -6, -8]]
    },
    forearm_left: {
      rotation: [[0, 16, -8, 0], [0.82, 24, 0, 0], [0.94, 4, 0, 0], [1.18, 4, 0, 0], [1.32, 14, 0, 0], [2.1, 16, -8, 0]]
    },
    arm_right: {
      rotation: [[0, 18, 4, 8], [0.75, 42, 12, 26], [1.35, 36, 10, 22], [2.1, 18, 4, 8]]
    },
    forearm_right: { rotation: [[0, 10, 0, 0], [0.75, 18, 0, 0], [2.1, 10, 0, 0]] },
    lance: { rotation: [[0, -22, 0, 0], [0.75, -44, 0, 0], [1.35, -38, 0, 0], [2.1, -22, 0, 0]] },
    wing_left_upper: {
      rotation: [[0, -3, 2, -6], [0.40, -6, 6, -16], [0.80, 4, 24, 6], [1.20, -6, 8, -16], [1.65, 4, 22, 4], [2.1, -3, 2, -6]]
    },
    wing_right_upper: {
      rotation: [[0, -3, -2, 6], [0.40, -6, -6, 16], [0.80, 4, -24, -6], [1.20, -6, -8, 16], [1.65, 4, -22, -4], [2.1, -3, -2, 6]]
    },
    wing_left_lower: {
      rotation: [[0, -2, 6, -2], [0.55, -6, 4, -12], [0.95, 4, 22, 6], [1.40, -4, 10, -10], [2.1, -2, 6, -2]]
    },
    wing_right_lower: {
      rotation: [[0, -2, -6, 2], [0.55, -6, -4, 12], [0.95, 4, -22, -6], [1.40, -4, -10, 10], [2.1, -2, -6, 2]]
    },
    leg_left: { rotation: [[0, 10, 0, -3], [0.85, 22, 0, -5], [2.1, 10, 0, -3]] },
    leg_right: { rotation: [[0, -12, 0, 3], [0.85, -24, 0, 5], [2.1, -12, 0, 3]] },
    halo: { rotation: [[0, 0, 0, 0, 'linear'], [2.1, 0, 540, 0, 'linear']] },
    cape: { rotation: [[0, -8, 0, 0], [0.85, -24, 0, 0], [1.50, -18, 0, 0], [2.1, -8, 0, 0]] },
    cape_lower: { rotation: [[0, -12, 0, 0], [0.95, -32, 0, 0], [2.1, -12, 0, 0]] },
    hair_back: { rotation: [[0, -6, 0, 0], [0.90, -20, 0, 0], [2.1, -6, 0, 0]] }
  });

  // 7. ASCEND SPEARS (1.8s loop): Radiant Seraphim Judgment with full rhythmic wing strokes & skyward conducting arms!
  addAnim('ascend_spears', 'loop', 1.8, {
    body: {
      position: [[0, 0, 11.5, 0], [0.45, 0, 14.2, 0], [0.9, 0, 16.0, 0], [1.35, 0, 13.4, 0], [1.8, 0, 11.5, 0]],
      rotation: [[0, 6, 0, -2], [0.9, 10, 0, 2], [1.8, 6, 0, -2]]
    },
    torso: { rotation: [[0, 4, -4, 0], [0.9, 8, 4, 0], [1.8, 4, -4, 0]] },
    head: { rotation: [[0, 10, 3, 0], [0.9, 16, -3, 0], [1.8, 10, 3, 0]] },
    arm_right: {
      rotation: [[0, 144, 0, 16], [0.45, 156, 4, 22], [0.9, 148, 0, 18], [1.35, 158, -4, 24], [1.8, 144, 0, 16]]
    },
    forearm_right: { rotation: [[0, 10, 0, 0], [0.9, 18, 0, 0], [1.8, 10, 0, 0]] },
    lance: { rotation: [[0, -56, 0, 0], [0.9, -62, 0, 0], [1.8, -56, 0, 0]] },
    arm_left: {
      rotation: [[0, 132, 0, -20], [0.45, 146, -4, -26], [0.9, 136, 0, -22], [1.35, 148, 4, -26], [1.8, 132, 0, -20]]
    },
    forearm_left: { rotation: [[0, 12, 0, 0], [0.9, 20, 0, 0], [1.8, 12, 0, 0]] },
    wing_left_upper: {
      rotation: [[0, -8, 2, -20], [0.45, 4, 24, 6], [0.9, -4, 16, -8], [1.35, 6, 26, 8], [1.8, -8, 2, -20]]
    },
    wing_right_upper: {
      rotation: [[0, -8, -2, 20], [0.45, 4, -24, -6], [0.9, -4, -16, 8], [1.35, 6, -26, -8], [1.8, -8, -2, 20]]
    },
    wing_left_lower: {
      rotation: [[0, -2, 12, -8], [0.25, -8, 4, -16], [0.7, 6, 24, 6], [1.15, -2, 14, -6], [1.6, 6, 24, 6], [1.8, -2, 12, -8]]
    },
    wing_right_lower: {
      rotation: [[0, -2, -12, 8], [0.25, -8, -4, 16], [0.7, 6, -24, -6], [1.15, -2, -14, 6], [1.6, 6, -24, -6], [1.8, -2, -12, 8]]
    },
    leg_left: { rotation: [[0, 12, 0, -4], [0.9, 20, 0, -6], [1.8, 12, 0, -4]] },
    leg_right: { rotation: [[0, -20, 0, 4], [0.9, -28, 0, 6], [1.8, -20, 0, 4]] },
    halo: { rotation: [[0, 0, 0, 0, 'linear'], [1.8, 0, 720, 0, 'linear']] },
    cape: { rotation: [[0, -18, 0, 0], [0.9, -30, 0, 0], [1.8, -18, 0, 0]] },
    cape_lower: { rotation: [[0, -24, 0, 0], [0.9, -38, 0, 0], [1.8, -24, 0, 0]] },
    hair_back: { rotation: [[0, -16, 0, 0], [0.9, -26, 0, 0], [1.8, -16, 0, 0]] }
  });

  // 8. AETHERIAL DIVE (3.10s — EXACTLY synced to 62 ticks: Sky Launch 0..0.60s, Apex Aim 0.60..1.10s, Comet Plunge 1.10..1.40s, Crater Impact 1.40..2.05s, Heroic Rise 2.05..3.10s!)
  addAnim('aetherial_dive', 'hold', 3.1, {
    body: {
      position: [[0, 0, 1.2, 0], [0.60, 0, 20.0, 4.0], [1.05, 0, 23.0, 6.0], [1.40, 0, -4.5, -5.5, 'linear'], [1.85, 0, -4.0, -4.0], [2.45, 0, 2.5, -1.0], [3.1, 0, 1.2, 0]],
      rotation: [[0, 0, 0, 0], [0.60, 16, 0, 0], [1.05, -24, 0, 0], [1.35, -42, 0, 0], [1.50, -26, 0, 0], [1.95, -18, 0, 0], [2.55, 4, 0, 0], [3.1, 0, 0, 0]]
    },
    torso: {
      rotation: [[0, 0, 0, 0], [0.60, 10, 0, 0], [1.10, -8, 12, 0], [1.42, -16, -14, 0], [1.95, -10, -8, 0], [3.1, 0, 0, 0]]
    },
    head: {
      rotation: [[0, 0, 0, 0], [0.60, -10, 0, 0], [1.10, 24, -10, 0], [1.45, 22, 10, 0], [1.95, 16, 6, 0], [3.1, 0, 0, 0]]
    },
    arm_right: {
      rotation: [[0, 18, 4, 8], [0.58, 148, 0, 16], [1.08, 114, 0, 4], [1.40, 74, -8, 6], [1.90, 64, -4, 10], [2.50, 32, 6, 14], [3.1, 18, 4, 8]]
    },
    forearm_right: {
      rotation: [[0, 10, 0, 0], [0.58, 12, 0, 0], [1.08, 0, 0, 0], [1.40, 4, 0, 0], [2.50, 18, 0, 0], [3.1, 10, 0, 0]]
    },
    lance: {
      rotation: [[0, -22, 0, 0], [0.58, -68, 0, 0], [1.08, -108, 0, 0], [1.40, -70, 0, 0], [1.90, -58, 0, 0], [2.50, -40, 0, 0], [3.1, -22, 0, 0]]
    },
    arm_left: {
      rotation: [[0, 18, -6, -8], [0.58, 124, 0, -18], [1.10, -26, 0, -22], [1.42, 46, -18, -8], [1.95, 38, -14, -10], [3.1, 18, -6, -8]]
    },
    forearm_left: {
      rotation: [[0, 16, -8, 0], [1.10, 8, 0, 0], [1.42, 34, -14, 0], [3.1, 16, -8, 0]]
    },
    leg_left: {
      rotation: [[0, 10, 0, -3], [0.60, 22, 0, -5], [1.15, -18, 0, -4], [1.42, 48, 0, -6], [1.95, 42, 0, -5], [2.55, 16, 0, -4], [3.1, 10, 0, -3]]
    },
    leg_right: {
      rotation: [[0, -12, 0, 3], [0.60, -24, 0, 5], [1.15, -34, 0, 4], [1.42, -42, 0, 6], [1.95, -36, 0, 5], [2.55, -18, 0, 4], [3.1, -12, 0, 3]]
    },
    wing_left_upper: {
      rotation: [[0, -3, 2, -6], [0.45, -8, 4, -22], [0.75, 6, 24, 4], [1.15, 14, 44, 0], [1.45, -8, 6, -20], [1.95, 0, 16, -6], [2.55, -6, 6, -14], [3.1, -3, 2, -6]]
    },
    wing_right_upper: {
      rotation: [[0, -3, -2, 6], [0.45, -8, -4, 22], [0.75, 6, -24, -4], [1.15, 14, -44, 0], [1.45, -8, -6, 20], [1.95, 0, -16, 6], [2.55, -6, -6, 14], [3.1, -3, -2, 6]]
    },
    wing_left_lower: {
      rotation: [[0, -2, 6, -2], [0.55, -6, 4, -14], [1.20, 14, 40, 2], [1.55, -6, 10, -12], [3.1, -2, 6, -2]]
    },
    wing_right_lower: {
      rotation: [[0, -2, -6, 2], [0.55, -6, -4, 14], [1.20, 14, -40, -2], [1.55, -6, -10, 12], [3.1, -2, -6, 2]]
    },
    cape: { rotation: [[0, -8, 0, 0], [0.60, -22, 0, 0], [1.25, -48, 0, 0], [1.55, -28, 0, 0], [3.1, -8, 0, 0]] },
    cape_lower: { rotation: [[0, -12, 0, 0], [1.30, -56, 0, 0], [1.70, -36, 0, 0], [3.1, -12, 0, 0]] },
    hair_back: { rotation: [[0, -6, 0, 0], [1.25, -40, 0, 0], [3.1, -6, 0, 0]] },
    halo: { rotation: [[0, 0, 0, 0, 'linear'], [3.1, 0, 720, 0, 'linear']] }
  });

  // 9. TEMPEST SPIRAL (2.20s — Dedicated Whirlwind Sweep synced to 44 ticks: Coil 0..0.55s, Spin Extension 0.60..1.40s, Flourish 1.45..2.20s!)
  addAnim('tempest_spiral', 'hold', 2.2, {
    body: {
      position: [[0, 0, 1.2, 0], [0.45, 0, -1.0, 0], [0.70, 0, 4.0, 0], [1.35, 0, 4.5, 0], [1.80, 0, 2.2, 0], [2.2, 0, 1.2, 0]],
      rotation: [[0, 0, 0, 0], [0.45, -10, 0, 6], [0.70, -12, 0, -10], [1.35, -12, 0, -10], [1.85, -4, 0, 0], [2.2, 0, 0, 0]]
    },
    torso: {
      rotation: [[0, 0, 0, 0], [0.45, 4, 34, 0], [0.65, -8, -28, 0], [1.35, -8, -28, 0], [1.85, 0, -8, 0], [2.2, 0, 0, 0]]
    },
    head: {
      rotation: [[0, 0, 0, 0], [0.65, 12, 24, 0], [1.35, 12, 24, 0], [2.2, 0, 0, 0]]
    },
    arm_right: {
      rotation: [[0, 18, 4, 8], [0.45, 44, 24, 36], [0.65, 84, -12, 54], [1.35, 84, -12, 54], [1.80, 36, 10, 18], [2.2, 18, 4, 8]]
    },
    forearm_right: {
      rotation: [[0, 10, 0, 0], [0.45, 24, 0, 0], [0.65, 0, 0, 0], [1.35, 0, 0, 0], [2.2, 10, 0, 0]]
    },
    lance: {
      rotation: [[0, -22, 0, 0], [0.45, -46, 0, 0], [0.65, -82, 0, 0], [1.35, -82, 0, 0], [1.80, -42, 0, 0], [2.2, -22, 0, 0]]
    },
    arm_left: {
      rotation: [[0, 18, -6, -8], [0.45, 50, -28, 12], [0.65, 68, -22, -48], [1.35, 68, -22, -48], [2.2, 18, -6, -8]]
    },
    wing_left_upper: {
      rotation: [[0, -3, 2, -6], [0.45, 4, -10, 4], [0.68, 8, 34, -8], [1.35, 8, 38, -10], [1.80, -2, 14, -10], [2.2, -3, 2, -6]]
    },
    wing_right_upper: {
      rotation: [[0, -3, -2, 6], [0.45, 4, 10, -4], [0.68, 8, -34, 8], [1.35, 8, -38, 10], [1.80, -2, -14, 10], [2.2, -3, -2, 6]]
    },
    wing_left_lower: { rotation: [[0, -2, 6, -2], [0.75, 8, 30, -4], [1.40, 8, 32, -6], [2.2, -2, 6, -2]] },
    wing_right_lower: { rotation: [[0, -2, -6, 2], [0.75, 8, -30, 4], [1.40, 8, -32, 6], [2.2, -2, -6, 2]] },
    cape: { rotation: [[0, -8, 0, 0], [0.70, -42, 20, 0], [1.35, -46, 24, 0], [2.2, -8, 0, 0]] },
    cape_lower: { rotation: [[0, -12, 0, 0], [0.75, -52, 26, 0], [1.40, -56, 28, 0], [2.2, -12, 0, 0]] },
    hair_back: { rotation: [[0, -6, 0, 0], [0.70, -34, 18, 0], [1.35, -38, 20, 0], [2.2, -6, 0, 0]] },
    halo: { rotation: [[0, 0, 0, 0, 'linear'], [2.2, 0, 720, 0, 'linear']] }
  });

  // 10. STAGGERED (1.6s loop): Heavy breathing exhausted kneel with shuddering drooped wings & sagging arms!
  addAnim('staggered', 'loop', 1.6, {
    body: {
      position: [[0, 0, -4.6, 0], [0.8, 0, -5.6, 0.4], [1.6, 0, -4.6, 0]],
      rotation: [[0, -16, 0, -2], [0.8, -20, 0, 2], [1.6, -16, 0, -2]]
    },
    torso: { rotation: [[0, -6, 0, 0], [0.8, -11, 0, 0], [1.6, -6, 0, 0]] },
    leg_left: { rotation: [[0, 46, 0, -4], [0.8, 50, 0, -5], [1.6, 46, 0, -4]] },
    leg_right: { rotation: [[0, -36, 0, 4], [0.8, -40, 0, 5], [1.6, -36, 0, 4]] },
    head: { rotation: [[0, -22, -4, 3], [0.8, -30, 4, -3], [1.6, -22, -4, 3]] },
    wing_left_upper: { rotation: [[0, 14, 18, 16], [0.8, 18, 24, 22], [1.6, 14, 18, 16]] },
    wing_right_upper: { rotation: [[0, 14, -18, -16], [0.8, 18, -24, -22], [1.6, 14, -18, -16]] },
    wing_left_lower: { rotation: [[0, 12, 16, 14], [0.8, 16, 20, 18], [1.6, 12, 16, 14]] },
    wing_right_lower: { rotation: [[0, 12, -16, -14], [0.8, 16, -20, -18], [1.6, 12, -16, -14]] },
    arm_right: { rotation: [[0, 24, 0, 10], [0.8, 28, 2, 14], [1.6, 24, 0, 10]] },
    forearm_right: { rotation: [[0, 14, 0, 0], [0.8, 18, 0, 0], [1.6, 14, 0, 0]] },
    lance: { rotation: [[0, -28, 0, 0], [0.8, -32, 0, 0], [1.6, -28, 0, 0]] },
    arm_left: { rotation: [[0, 20, 0, -10], [0.8, 24, -2, -14], [1.6, 20, 0, -10]] },
    forearm_left: { rotation: [[0, 16, 0, 0], [0.8, 20, 0, 0], [1.6, 16, 0, 0]] },
    cape: { rotation: [[0, -6, 0, 0], [0.8, -10, 0, 0], [1.6, -6, 0, 0]] },
    hair_back: { rotation: [[0, 8, 0, 0], [0.8, 14, 0, 0], [1.6, 8, 0, 0]] }
  });

  Undo.finishEdit('Build Aether Bedrock Mobs style Valkyrie Queen v3');
  Canvas.updateAll();

  const bbmodelText = Codecs.project.compile();
  fs.writeFileSync(path.join(MODELING_DIR, 'remastered_valkyrie_queen.bbmodel'), bbmodelText, 'utf8');
  const geoRaw = Codecs.bedrock.compile();
  fs.writeFileSync(path.join(GEO_DIR, 'remastered_valkyrie_queen.geo.json'), geoRaw, 'utf8');
  const animObj = Animator.buildFile(null, Animation.all.map(a => a.name));
  fs.writeFileSync(path.join(ANIM_DIR, 'remastered_valkyrie_queen.animation.json'), JSON.stringify(animObj, null, 2), 'utf8');

  return {
    ok: true,
    cubes: Cube.all.length,
    groups: Group.all.length,
    animations: Animation.all.map(a => a.name)
  };
})();
