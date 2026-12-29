"""Walks through the installed app on an emulator the way a person does, checks what each screen says, and keeps pictures of them.
    python3 walk.py <folder for the pictures> <part> [part ...]      parts: tests crisis spanish trauma care history about look
The care list is read from the site as the app does (a plain file, no visit is counted); links are followed with the network off."""
import datetime, json, os, re, subprocess, sys, time, xml.etree.ElementTree as ET

OUT, PARTS = sys.argv[1], sys.argv[2:]
APP = "me.onlinetherapy.tests"
ADB = [os.environ["ANDROID_HOME"] + "/platform-tools/adb", "-s", os.environ.get("SERIAL", "emulator-5580")]


def adb(*args, binary=False, stdin=None):
    out = subprocess.run([*ADB, *args], capture_output=True, timeout=60, input=stdin).stdout
    return out if binary else out.decode(errors="replace")


def nodes():
    for _ in range(6):
        adb("shell", "rm", "-f", "/sdcard/ui.xml")
        adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        try:
            root = ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml"))
        except ET.ParseError:
            time.sleep(0.4)
            continue
        found = []
        for n in root.iter("node"):
            box = [int(v) for v in re.findall(r"-?\d+", n.get("bounds", ""))]
            for words in {n.get("text"), n.get("content-desc")} - {"", None}:
                found.append((words, box))
        return found
    sys.exit("the screen could not be read")


def match(w, words):
    return words.search(w) if isinstance(words, re.Pattern) else w == words


def seen(words):
    return any(match(w, words) for w, _ in nodes())


def find(words, seconds=12, last=False):
    until = time.time() + seconds
    while True:
        now = nodes()
        hits = [b for w, b in now if match(w, words) and b[3] > b[1]]
        if hits:
            return hits[-1 if last else 0]
        if time.time() > until:
            shot("missing")
            sys.exit(f"not on the screen: {words}\n" + "\n".join(w for w, _ in now))
        time.sleep(0.3)


def tap(words, wait=0.35, **how):
    b = find(words, **how)
    adb("shell", "input", "tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2))
    time.sleep(wait)


def shot(name):
    time.sleep(0.7)
    open(f"{OUT}/{name}.png", "wb").write(adb("exec-out", "screencap", "-p", binary=True))
    print("picture", name, flush=True)


def scroll(up=False):
    w, h = map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1])
    a, b = (0.3, 0.72) if up else (0.72, 0.3)
    adb("shell", "input", "swipe", str(w // 2), str(int(h * a)), str(w // 2), str(int(h * b)), "350")
    time.sleep(0.6)


def scroll_to(words, up=False):
    for _ in range(14):
        if seen(words):
            return find(words, 1)
        scroll(up)
    return find(words, 1)


def back():
    adb("shell", "input", "keyevent", "BACK")
    time.sleep(0.6)


def start(fresh=True):
    adb("shell", "am", "force-stop", APP)
    if fresh:
        adb("shell", "pm", "clear", APP)
    adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
    find("Tests", 40)
    clock()


def clock():
    """The status bar of a store picture: 9:41, full, nothing waiting."""
    demo = ["shell", "am", "broadcast", "-a", "com.android.systemui.demo", "-e", "command"]
    adb("shell", "settings", "put", "global", "sysui_demo_allowed", "1")
    adb(*demo, "enter")
    adb(*demo, "clock", "-e", "hhmm", "0941")
    adb(*demo, "battery", "-e", "level", "100", "-e", "plugged", "false")
    adb(*demo, "network", "-e", "wifi", "show", "-e", "level", "4", "-e", "fully", "true")
    adb(*demo, "notifications", "-e", "visible", "false")


def intents(tag="ActivityTaskManager:I"):
    return re.findall(r"START u0 (.*)", adb("logcat", "-d", tag, "*:S"))


def follow(words, expect, **how):
    """Presses a link and reads where the phone was sent."""
    adb("logcat", "-c")
    tap(words, wait=1.5, **how)
    sent = intents()
    # Since Android 16 the log keeps an address's end to itself; LinkTest.kt checks each one to the letter.
    hidden = expect.split("/")[0] + "/..."
    assert any(expect in s or hidden in s for s in sent), f"{words} did not open {expect}: {sent}"
    print("opens", expect, flush=True)
    adb("shell", "am", "force-stop", "com.android.chrome")
    adb("shell", "am", "start", "-W", "-n", f"{APP}/.MainActivity")
    time.sleep(0.8)


def network(on):
    adb("shell", "cmd", "connectivity", "airplane-mode", "disable" if on else "enable")
    time.sleep(2)


def answer(labels, first=1, total=None, word="Question", of="of"):
    for i, label in enumerate(labels):
        find(f"{word} {first + i} {of} {total or len(labels)}")
        tap(label)


SOME = ["Several days", "More than half the days", "Nearly every day", "Not at all"]


def tests():
    start()
    shot("tests")
    tap("Start")
    find("Patient Health Questionnaire-9")
    shot("intro")
    tap("Start")
    find("Question 1 of 16")
    shot("question")
    phq = [2, 2, 3, 2, 1, 2, 1, 1, 0]
    gad = [2, 2, 2, 1, 1, 2, 1]
    name = ["Not at all", "Several days", "More than half the days", "Nearly every day"]
    for i, v in enumerate(phq + gad):
        find(f"Question {i + 1} of 16")
        if i == 4:
            back()
            find("Question 4 of 16")
            shot("chosen")
            tap(name[phq[3]])
            find("Question 5 of 16")
        tap(name[v])
    find("Not scored")
    tap("Somewhat difficult")
    find("Your PHQ-9 score")
    find(str(sum(phq)))
    shot("result")
    scroll()
    find(str(sum(gad)))
    shot("result-2")
    scroll_to("Remind me to take it again")
    tap("Remind me to take it again")
    find("In 2 weeks")
    shot("remind")
    tap("In 2 weeks")
    tap(re.compile("^Allow$"))
    find(re.compile("^You will get one reminder on "))
    jobs = adb("shell", "dumpsys", "jobscheduler", APP)
    assert "SystemJobService" in jobs, "no reminder was scheduled"
    shot("reminded")
    adb("logcat", "-c")
    scroll_to("Share with my doctor", up=True)
    tap("Share with my doctor", wait=2)
    shot("share")
    assert any("CHOOSER" in s for s in intents()), "nothing to share with"
    back()
    scroll_to("See therapists you can start with", up=True)
    tap("See therapists you can start with")
    find("Your state")
    find("Therapy")
    print("PHQ-9 and GAD-7 answered, scored, shared, reminded; the result leads to care", flush=True)


def crisis():
    start()
    scroll_to("PHQ-9 depression test")
    tap("PHQ-9 depression test")
    tap("Start")
    answer(["Not at all"] * 8, total=9)
    find("Question 9 of 9")
    tap("Several days")
    find("Please talk to someone today.")
    shot("crisis")
    follow("Call 988", "tel:")
    follow("Text 988", "smsto:")
    scroll_to("Continue")
    tap("Continue")
    find("Not scored")
    tap("Not difficult at all")
    find("Please talk to someone today.")
    shot("crisis-result")
    everything = {w for w, _ in nodes()}
    for _ in range(4):
        scroll()
        everything |= {w for w, _ in nodes()}
    assert "See therapists you can start with" not in everything, "a service is offered beside the crisis line"
    assert "Share with my doctor" in everything
    print("the self-harm answer shows 988 first and offers no service", flush=True)


def spanish():
    start()
    scroll_to("PHQ-9 y GAD-7 en español")
    tap("PHQ-9 y GAD-7 en español")
    find("Empezar")
    shot("es-intro")
    tap("Empezar")
    for i in range(16):
        find(f"Pregunta {i + 1} de 16")
        if i == 0: shot("es-question")
        if i == 8:
            tap("Varios días")
            find("Por favor, hable con alguien hoy.")
            shot("es-crisis")
            tap("Ningún día")
        else:
            tap("Más de la mitad de los días")
    find("No suma puntos")
    shot("es-impact")
    tap(re.compile("^(Algo|Un poco) difícil"))
    find("Puntaje del PHQ-9")
    find("16")
    shot("es-result")
    network(False)
    scroll_to("Ver terapia en español")
    follow("Ver terapia en español", "onlinetherapy.me/es/test-de-depresion")
    network(True)


def trauma():
    start()
    scroll_to("PC-PTSD-5 short PTSD test")
    tap("PC-PTSD-5 short PTSD test")
    tap("Start")
    shot("gate")
    tap("No")
    find("Your PC-PTSD-5 score")
    shot("gate-result")
    tap("Done")
    scroll_to("ADHD test for adults (ASRS)")
    tap("ADHD test for adults (ASRS)")
    shot("adhd-intro")
    tap("Start")
    find("Question 1 of 6")
    shot("adhd-question")
    answer(["Often"] * 6)
    find("Your ASRS v1.1 score")
    shot("adhd-result")
    scroll_to("See who can evaluate you")
    tap("See who can evaluate you")
    find("ADHD evaluation")


def care():
    start()
    tap("Find care")
    find(re.compile("^Choose your state"))
    tap("Your state")
    find("Alabama")
    shot("states")
    scroll_to("Texas")
    tap("Texas", wait=1)
    find(re.compile(r"^\d+ you can start in Texas$"), 20)
    time.sleep(3)
    shot("care")
    tap("Paying with")
    shot("payers")
    tap("Blue Cross Blue Shield", wait=1)
    find(re.compile(r"^\d+ you can start in Texas$"))
    time.sleep(3)
    shot("care-plan")
    network(False)
    follow("Rula", "onlinetherapy.me/services/")
    tap("Your state")
    scroll_to("Vermont")
    tap("Vermont", wait=1)
    find(re.compile("in Vermont"), 20)
    shot("care-offline")
    tap("Kind of care")
    tap("Medication", wait=1)
    tap("Paying with")
    scroll_to("Kaiser Permanente")
    tap("Kaiser Permanente", wait=1)
    shot("care-none")
    network(True)
    print("the list works from the site and without a connection", flush=True)


def seed():
    """Ten weeks of results, put in the app's own file (the emulator lets the walk do that; a phone does not)."""
    phq = [[2, 2, 2, 3, 2, 2, 2, 1, 0], [2, 2, 2, 2, 2, 1, 2, 1, 0], [1, 2, 2, 2, 1, 1, 2, 0, 0], [1, 1, 2, 2, 1, 1, 1, 0, 0], [1, 1, 1, 1, 1, 1, 0, 0, 0]]
    gad = [[2, 3, 2, 2, 2, 2, 1], [2, 2, 2, 2, 1, 2, 1], [2, 2, 1, 2, 1, 1, 1], [1, 1, 1, 1, 1, 1, 1], [1, 1, 1, 1, 0, 1, 0]]
    now = datetime.datetime.now().replace(hour=19, minute=24, second=0)
    rows = [{"slug": "phq-9-and-gad-7", "at": int((now - datetime.timedelta(days=1 + 14 * (4 - i))).timestamp() * 1000), "id": str(i),
             "parts": [{"key": "phq-9", "answers": p, "score": sum(p)}, {"key": "gad-7", "answers": g, "score": sum(g)}]} for i, (p, g) in enumerate(zip(phq, gad))]
    adb("shell", "am", "force-stop", APP)
    adb("root")
    time.sleep(1.5)
    adb("wait-for-device")
    own = adb("shell", "stat", "-c", "%U", f"/data/data/{APP}").strip()
    adb("shell", f"mkdir -p /data/data/{APP}/files && cat > /data/data/{APP}/files/results.json", stdin=json.dumps(rows).encode())
    adb("shell", f"chown -R {own}:{own} /data/data/{APP}/files && restorecon -R /data/data/{APP}/files")


def history():
    start()
    tap("History")
    find("No results yet")
    shot("history-empty")
    seed()
    start(fresh=False)
    tap("History")
    find("Last: 6 of 27, mild")
    shot("history")
    tap("GAD-7")
    find("Last: 5 of 21, mild")
    shot("history-gad")
    scroll()
    scroll()
    tap(re.compile("PM$"), last=True)
    find("Your PHQ-9 score")
    find("16")
    shot("saved")
    tap("Delete this result")
    shot("delete")
    tap("Delete", last=True)
    find("Results")
    adb("shell", "am", "force-stop", APP)
    start(fresh=False)
    tap("History")
    find("Last: 6 of 27, mild")
    left = adb("shell", "cat", f"/data/data/{APP}/files/results.json")
    assert left.count('"slug"') == 4, "the deleted result is still in the file"
    tap("About")
    scroll_to("Delete all results")
    tap("Delete all results")
    tap("Delete", last=True)
    tap("History")
    find("No results yet")
    assert "results.json" not in adb("shell", "ls", f"/data/data/{APP}/files"), "the file is still there"
    print("history charted, one result deleted, then all", flush=True)


def about():
    start()
    tap("About")
    shot("about")
    network(False)
    follow("Call 988", "tel:")
    scroll_to("Privacy policy")
    shot("about-2")
    follow("Privacy policy", "onlinetherapy.me/legal/privacy")
    network(True)


def look():
    """Pictures only, for the dark and the large-text look."""
    mark = os.environ.get("LOOK", "look")
    start()
    shot(f"{mark}-tests")
    tap("Start")
    tap("Start")
    shot(f"{mark}-question")
    for i in range(16):
        find(f"Question {i + 1} of 16")
        scroll_to("More than half the days") if i != 8 else scroll_to("Several days")
        tap("More than half the days" if i != 8 else "Several days")
        if i == 8:
            find("Please talk to someone today.")
            shot(f"{mark}-crisis")
            scroll_to("Continue")
            tap("Continue")
    scroll_to("Very difficult")
    tap("Very difficult")
    find("Please talk to someone today.")
    scroll_to("Your GAD-7 score")
    shot(f"{mark}-result")
    tap("Done")
    seed()
    start(fresh=False)
    tap("History")
    shot(f"{mark}-history")
    tap("Find care")
    tap("Your state")
    scroll_to("California")
    shot(f"{mark}-states")
    tap("California", wait=1)
    find(re.compile("in California"), 20)
    time.sleep(3)
    shot(f"{mark}-care")
    scroll()
    shot(f"{mark}-care-2")
    tap("About")
    shot(f"{mark}-about")


for part in PARTS:
    began = time.time()
    globals()[part]()
    print(f"{part}: passed in {time.time() - began:.0f} s", flush=True)
crash = adb("logcat", "-d", "-b", "crash")
assert APP not in crash, crash[-3000:]
