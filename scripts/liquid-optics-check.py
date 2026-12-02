"""Check the production liquid capsule against a repeatable backdrop on the test emulator."""
import io
import re
import sys
import time

from device_driver import Device, PROBE, ROOT

sys.path.insert(0, str(ROOT / ".tools/python-libs"))
from PIL import Image, ImageChops, ImageStat


def shot(device):
    return Image.open(io.BytesIO(device.adb("exec-out", "screencap", "-p", binary=True))).convert("RGB")


def difference(first, second, region):
    diff = ImageChops.difference(first.crop(region), second.crop(region))
    return sum(ImageStat.Stat(diff).mean) / 3


def capsule(device, dark, refraction):
    device.adb("shell", "am", "start", "-S", "-n", "app.biliflow/.GlassFixtureActivity",
               "--ez", "liquid", "true", "--ez", "dark", str(dark).lower(),
               "--ef", "refraction", str(refraction))
    node = next(n for n in device.wait("右") if n.get("content-desc") == "右")
    bounds = tuple(map(int, re.findall(r"-?\d+", node.get("bounds"))))
    time.sleep(0.6)
    return bounds, shot(device)


def check(device, dark):
    (left, top, right, bottom), flat = capsule(device, dark, 0)
    _, rest = capsule(device, dark, 0.82)
    x, y = (left + right) // 2, (top + bottom) // 2
    height = bottom - top
    lip = (left, top - height // 14, x, top + height // 8)
    assert difference(flat, rest, lip) > 1, "Enabling refraction produced no visible lip"
    region = (left - (right - left), top - height // 8, right, bottom + height // 8)
    assert difference(rest, shot(device), region) < 0.6, "Stationary material flickers"
    # Hold on the selected (left) segment, so release should restore the same material.
    press_x = x - (right - left)
    device.probe("press", x=press_x, y=y, hold=500)
    pressed = Image.open(io.BytesIO(device.adb("exec-out", "cat", PROBE + "press-hold.png", binary=True))).convert("RGB")
    assert difference(rest, pressed, region) > 2, "Missing touch response"
    time.sleep(1)
    assert difference(rest, shot(device), region) < 0.8, "Material did not settle after release"
    device.wait("选择次数：1")
    device.swipe(press_x - 28, y, press_x + 28, y)
    device.wait("选择次数：1", timeout=3)
    device.swipe(press_x, y, x, y - 3 * height)
    device.wait("选择次数：1", timeout=3)
    time.sleep(1)
    delta = difference(rest, shot(device), region)
    assert delta < 0.8, ("Cancelled drag left a selection or highlight", delta)
    device.swipe(press_x, y, x, y)
    node = next(n for n in device.wait("右") if n.get("content-desc") == "右")
    assert "true" in (node.get("selected"), node.get("checked")), "Horizontal drag failed to select"
    selected = shot(device)
    device.tap("切换底图")
    assert difference(selected, shot(device), region) > 10, "Material did not follow the changed backdrop"
    print(("dark" if dark else "light") + " optics, touch, cancellation, selection and live sampling passed", flush=True)


def check_flat_and_selector(device):
    device.adb("shell", "am", "start", "-S", "-n", "app.biliflow/.GlassFixtureActivity",
               "--ez", "liquid", "true", "--ez", "solid", "true", "--ez", "selector", "true")
    node = next(n for n in device.wait("右") if n.get("content-desc") == "右")
    left, top, right, bottom = map(int, re.findall(r"-?\d+", node.get("bounds")))
    im = shot(device)
    # Two symmetrical points in the unselected side of the capsule, away from its label.
    x, offset = right - 36, (bottom - top) // 10
    distance = sum(abs(a - b) for a, b in zip(im.getpixel((x, top + offset)), im.getpixel((x, bottom - offset))))
    assert distance <= 4, ("Directional lighting on a uniform background", distance)
    device.tap("展开选项")
    option = device.wait("1080P")[-1]
    assert device.wait("当前画质 自动", timeout=3), "Original trigger disappeared"
    disabled = device.wait("4K")[-1]
    device.tap_node(disabled)
    assert device.find("1080P"), "Unavailable option closed the selector"
    device.tap_node(option)
    device.wait("当前画质 1080P")
    assert not device.find("4K"), "Selecting an option did not collapse the original control"
    print("Uniform glass and inline quality selection passed", flush=True)


if __name__ == "__main__":
    device = Device()
    try:
        for dark in (False, True):
            check(device, dark)
        check_flat_and_selector(device)
    finally:
        device.adb("shell", "am", "force-stop", "app.biliflow")
