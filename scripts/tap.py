"""Tap a UI element on the connected emulator by its visible text (screenshot helper)."""
import re, subprocess, sys, time

def dump():
    subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True)
    return subprocess.run(["adb", "shell", "cat", "/sdcard/ui.xml"], capture_output=True, text=True, encoding="utf-8").stdout

def find(text, xml):
    for m in re.finditer(r'<node [^>]*?>', xml):
        node = m.group(0)
        t = re.search(r' text="([^"]*)"', node)
        d = re.search(r' content-desc="([^"]*)"', node)
        if (t and t.group(1) == text) or (d and d.group(1) == text):
            b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
            x1, y1, x2, y2 = map(int, b.groups())
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None

if __name__ == "__main__":
    text = sys.argv[1]
    hold = len(sys.argv) > 2 and sys.argv[2] == "hold"
    for _ in range(3):
        pos = find(text, dump())
        if pos:
            x, y = pos
            if hold:
                subprocess.run(["adb", "shell", "input", "swipe", str(x), str(y), str(x), str(y), "2500"])
            else:
                subprocess.run(["adb", "shell", "input", "tap", str(x), str(y)])
            print(f"tapped {text!r} at {x},{y}")
            sys.exit(0)
        time.sleep(2)
    print(f"not found: {text!r}")
    sys.exit(1)
