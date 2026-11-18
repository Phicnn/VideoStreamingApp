"""Build BESWatch launcher assets from the supplied 512x512 brand image.

The source mark is preserved; only its uniform navy backdrop is made transparent for
adaptive foreground layers. No new logo artwork is generated.
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "docs" / "evidence" / "beswatch-logo-source.png"
RES = ROOT / "app" / "src" / "main" / "res"
EVIDENCE = ROOT / "docs" / "evidence"
NAVY = (7, 13, 49)
TURQUOISE = (69, 255, 192)
WHITE = (255, 255, 255)


def remove_uniform_background(image: Image.Image, tolerance: int = 20) -> Image.Image:
    rgba = image.convert("RGBA")
    pixels = rgba.load()
    width, height = rgba.size
    for y in range(height):
        for x in range(width):
            red, green, blue, _ = pixels[x, y]
            distance = max(abs(red - NAVY[0]), abs(green - NAVY[1]), abs(blue - NAVY[2]))
            if distance <= 5:
                alpha = 0
            elif distance >= tolerance:
                alpha = 255
            else:
                alpha = round((distance - 5) * 255 / (tolerance - 5))
            pixels[x, y] = (red, green, blue, alpha)
    bbox = rgba.getchannel("A").getbbox()
    if bbox is None:
        raise RuntimeError("No non-background logo pixels found")
    return rgba.crop(bbox)


def fit(image: Image.Image, max_width: int, max_height: int) -> Image.Image:
    scale = min(max_width / image.width, max_height / image.height)
    return image.resize(
        (max(1, round(image.width * scale)), max(1, round(image.height * scale))),
        Image.Resampling.LANCZOS,
    )


def centered(canvas_size: int, mark: Image.Image, max_width: int, max_height: int) -> Image.Image:
    canvas = Image.new("RGBA", (canvas_size, canvas_size), (0, 0, 0, 0))
    fitted = fit(mark, max_width, max_height)
    canvas.alpha_composite(
        fitted,
        ((canvas_size - fitted.width) // 2, (canvas_size - fitted.height) // 2),
    )
    return canvas


def legacy_icon(mark: Image.Image, size: int) -> Image.Image:
    canvas = Image.new("RGBA", (512, 512), NAVY + (255,))
    fitted = fit(mark, 400, 420)
    canvas.alpha_composite(
        fitted,
        ((512 - fitted.width) // 2, (512 - fitted.height) // 2),
    )
    return canvas.resize((size, size), Image.Resampling.LANCZOS)


def make_banner(mark: Image.Image) -> Image.Image:
    canvas = Image.new("RGBA", (640, 360), NAVY + (255,))
    draw = ImageDraw.Draw(canvas)
    # Very restrained navy lift, not a light outer background.
    for y in range(360):
        shade = round(49 + 10 * (y / 359))
        draw.line((0, y, 640, y), fill=(7, 12, shade, 255))
    logo = fit(mark, 160, 190)
    canvas.alpha_composite(logo, (30, (360 - logo.height) // 2))
    font = ImageFont.truetype("C:/Windows/Fonts/segoeuib.ttf", 82)
    x = 30 + logo.width + 30
    baseline = 180
    draw.text((x, baseline), "BES", font=font, fill=WHITE + (255,), anchor="lm")
    bes_width = draw.textlength("BES", font=font)
    draw.text((x + bes_width, baseline), "Watch", font=font, fill=TURQUOISE + (255,), anchor="lm")
    return canvas.convert("RGB")


def main() -> None:
    source = Image.open(SOURCE).convert("RGB")
    mark = remove_uniform_background(source)
    EVIDENCE.mkdir(parents=True, exist_ok=True)
    mark.save(EVIDENCE / "beswatch-logo-transparent.png")

    foreground = RES / "drawable-nodpi" / "ic_launcher_foreground.png"
    foreground.parent.mkdir(parents=True, exist_ok=True)
    centered(432, mark, 270, 270).save(foreground)

    monochrome = RES / "drawable-nodpi" / "ic_launcher_monochrome.png"
    mask = centered(432, mark, 270, 270)
    white_mark = Image.new("RGBA", mask.size, (0, 0, 0, 0))
    alpha = mask.getchannel("A")
    white_mark.putalpha(alpha)
    white_mark.paste(WHITE + (255,), (0, 0, mask.width, mask.height), alpha)
    white_mark.save(monochrome)

    densities = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
    for density, size in densities.items():
        directory = RES / f"mipmap-{density}"
        directory.mkdir(parents=True, exist_ok=True)
        icon = legacy_icon(mark, size)
        icon.save(directory / "ic_launcher.png")
        icon.save(directory / "ic_launcher_round.png")

    banner = make_banner(mark)
    banner.save(RES / "drawable-nodpi" / "catalog_tv_banner.png")
    banner.save(EVIDENCE / "phase7d-tv-banner.png")

    print("logo bbox", mark.size)
    print("foreground", foreground.stat().st_size)
    print("monochrome", monochrome.stat().st_size)
    print("banner", banner.size, (RES / "drawable-nodpi" / "catalog_tv_banner.png").stat().st_size)


if __name__ == "__main__":
    main()
