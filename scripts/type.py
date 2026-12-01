"""Type text on the emulator, including apostrophes (screenshot helper). Usage: type.py "text" [clear]"""
import subprocess, sys

text = sys.argv[1]
if len(sys.argv) > 2 and sys.argv[2] == "clear":
    subprocess.run(["adb", "shell", "input", "keyevent", "KEYCODE_MOVE_END"])
    subprocess.run(["adb", "shell", "input keyevent " + " ".join(["67"] * 120)])
escaped = text.replace("'", "\\'").replace(" ", "%s").replace("?", "\\?").replace("(", "\\(").replace(")", "\\)")
subprocess.run(["adb", "shell", "input text " + escaped])
