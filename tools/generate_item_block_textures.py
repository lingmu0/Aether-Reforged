from pathlib import Path
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parents[1]
TEX = ROOT / "src/main/resources/assets/aether_reforged/textures"
(TEX / "block").mkdir(parents=True, exist_ok=True)
(TEX / "item").mkdir(parents=True, exist_ok=True)


def save_rematch_altar():
    # Top: Aether carved marble + golden celestial ring + glowing blue center sigil
    top = Image.new("RGBA", (16, 16), (125, 128, 134, 255))
    d = ImageDraw.Draw(top)
    d.rectangle([0, 0, 15, 15], outline=(90, 92, 98, 255))
    d.rectangle([1, 1, 14, 14], outline=(168, 172, 180, 255))
    d.rectangle([3, 3, 12, 12], outline=(224, 178, 52, 255))
    d.rectangle([4, 4, 11, 11], fill=(64, 68, 76, 255))
    d.rectangle([6, 6, 9, 9], fill=(79, 168, 255, 255))
    d.rectangle([7, 7, 8, 8], fill=(210, 245, 255, 255))
    top.save(TEX / "block/rematch_altar_top.png")

    # Side: Carved Aether stone + gold trim + glowing cyan rune pillar
    side = Image.new("RGBA", (16, 16), (122, 124, 128, 255))
    ds = ImageDraw.Draw(side)
    ds.rectangle([0, 0, 15, 2], fill=(166, 168, 174, 255))
    ds.rectangle([0, 2, 15, 3], fill=(224, 178, 52, 255))
    ds.rectangle([0, 13, 15, 15], fill=(84, 86, 92, 255))
    ds.rectangle([5, 5, 10, 12], fill=(62, 65, 72, 255))
    ds.rectangle([7, 6, 8, 11], fill=(79, 168, 255, 255))
    ds.point((7, 8), fill=(215, 248, 255, 255))
    side.save(TEX / "block/rematch_altar_side.png")


def save_bronze_core_shard():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # Stone-framed glowing blue Slider crystal shard
    pts = [(8, 1), (13, 6), (11, 14), (5, 14), (3, 6)]
    d.polygon(pts, fill=(108, 108, 112, 255), outline=(64, 64, 68, 255))
    d.polygon([(8, 3), (11, 7), (9, 12), (7, 12), (5, 7)], fill=(65, 156, 250, 255))
    d.rectangle([7, 6, 8, 9], fill=(185, 236, 255, 255))
    img.save(TEX / "item/bronze_core_shard.png")


def save_valkyrie_plume():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # Graceful pearlescent white-periwinkle Valkyrie feather with golden quill
    for i in range(11):
        x = 3 + i
        y = 12 - i
        d.rectangle([x, y, x + 2, y + 2], fill=(231, 237, 253, 255))
        if i > 1:
            d.point((x + 1, y - 1), fill=(250, 251, 255, 255))
            d.point((x + 2, y + 1), fill=(182, 192, 220, 255))
    for i in range(5):
        d.point((2 + i, 13 - i), fill=(232, 182, 39, 255))
    d.point((13, 2), fill=(255, 238, 138, 255))
    img.save(TEX / "item/valkyrie_plume.png")


def save_solar_ember():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # Incandescent Sun Spirit orb framed by tiny dark iron prongs
    d.ellipse([3, 3, 12, 12], fill=(224, 74, 16, 255), outline=(170, 22, 4, 255))
    d.ellipse([5, 5, 10, 10], fill=(248, 166, 24, 255))
    d.rectangle([7, 7, 8, 8], fill=(255, 246, 175, 255))
    # Solar rays
    for px, py in [(8, 1), (8, 14), (1, 8), (14, 8), (3, 3), (12, 3), (3, 12), (12, 12)]:
        d.point((px, py), fill=(255, 198, 56, 255))
    img.save(TEX / "item/solar_ember.png")


if __name__ == "__main__":
    save_rematch_altar()
    save_bronze_core_shard()
    save_valkyrie_plume()
    save_solar_ember()
    print("Generated all Aether: Reforged item and block textures cleanly.")
