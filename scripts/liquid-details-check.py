"""Exercise the real video-details chrome with offline content in both UI modes."""
import re
import time

from device_driver import Device, ROOT


def bounds(node):
    return tuple(map(int, re.findall(r"-?\d+", node.get("bounds"))))


def tagged(device, name):
    return next(node for node in device.tree().iter("node") if node.get("resource-id") == name)


def width(device, tag):
    x, _, right, _ = bounds(tagged(device, tag))
    return right - x


def content_swipe(device, direction):
    y = 1040 if direction == "up" else 730
    dy = -310 if direction == "up" else 235
    device.swipe(355, y, 355, y + dy, 430)
    time.sleep(0.4)


def start(device, classic):
    device.adb("shell", "am", "start", "-S", "-n", "app.biliflow/.GlassFixtureActivity",
               "--ez", "details", "true", "--ez", "classic", str(classic).lower())
    device.wait("简介与推荐")


def run(device):
    start(device, False)
    tag = "liquid_video_details_tabs"
    tagged(device, "liquid_video_card")
    expanded = width(device, tag)
    content_swipe(device, "up")
    compact = width(device, tag)
    assert 0.69 < compact / expanded < 0.76, (compact, expanded)
    device.tap("评论 · 28")
    device.wait("评论内容 1")
    time.sleep(0.45)
    assert abs(width(device, tag) - expanded) <= 2
    content_swipe(device, "up")
    assert abs(width(device, tag) - compact) <= 2
    content_swipe(device, "down")
    assert abs(width(device, tag) - expanded) <= 2
    device.swipe(130, 960, 590, 960, 450)
    tagged(device, "video_details_page_0")
    assert abs(width(device, tag) - compact) <= 2
    content_swipe(device, "down")
    assert abs(width(device, tag) - expanded) <= 2
    (ROOT / ".tools/video-detail-liquid.png").write_bytes(device.adb("exec-out", "screencap", "-p", binary=True))
    print("Liquid: both lists compact and expand independently, tab tap and pager swipe passed", flush=True)

    start(device, True)
    tag = "classic_video_details_tabs"
    classic = width(device, tag)
    assert not any(n.get("resource-id") == "liquid_video_card" for n in device.tree().iter("node"))
    content_swipe(device, "up")
    assert width(device, tag) == classic
    device.tap("评论 · 28")
    device.wait("评论内容 1")
    content_swipe(device, "up")
    assert width(device, tag) == classic
    print("Classic: original detail tabs stay the same size and cards use the classic layout", flush=True)


if __name__ == "__main__":
    run(Device())
