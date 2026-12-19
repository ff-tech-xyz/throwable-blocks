"""Boots a real dedicated server per loader and Minecraft version with the merged Throwable Blocks jar.

Usage: python3 tools/server-smoke.py <merged jar> [loader:mc ...]
Needs Java 25 (JAVA env var, or java on PATH) and internet; writes ~/claude-builds/smoke/<loader>-<mc>/ and prints one PASS/FAIL line per server.
"""
import glob, json, os, re, shutil, subprocess, sys, time, urllib.request, xml.etree.ElementTree as ET

HOME = os.path.expanduser("~")
JAVA = os.environ.get("JAVA") or shutil.which("java") or "java"
ROOT = os.path.join(HOME, "claude-builds", "smoke")
FABRIC_API = {  # Fabric API build per Minecraft version (from the Gradle cache / Modrinth)
    "26.1": "0.145.1+26.1", "26.1.1": "0.145.1+26.1", "26.1.2": "0.155.3+26.1.2",
    "26.2": "0.161.0+26.2", "26.3": "0.168.0+26.3", "26.4": "0.169.2+26.4",
}
LOADER = "0.19.5"
# Fabric API for 26.4 needs Fabric Loader 0.20+; the mod itself still allows 0.19.5.
LOADERS = {"26.4": "0.20.1"}
# Mixin writes every class it changed to .mixin.out/, which proves the hooks really applied.
EXPORT = "-Dmixin.debug.export=true"
HOOKED = ["net/minecraft/world/entity/Display", "net/minecraft/world/entity/Display$BlockDisplay", "net/minecraft/server/level/ServerLevel$EntityCallbacks", "net/minecraft/world/entity/item/FallingBlockEntity", "net/minecraft/world/entity/item/PrimedTnt", "net/minecraft/server/level/ChunkMap"]

def get(url, dest):
    if not os.path.exists(dest):
        urllib.request.urlretrieve(url, dest)
    return dest

def neoforge_version(mc):
    meta = urllib.request.urlopen(
        "https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml").read()
    versions = [v.text for v in ET.fromstring(meta).iter("version")]
    prefix = mc + ".0." if mc.count(".") == 1 else mc + "."
    matches = [v for v in versions if v.startswith(prefix)]
    return matches[-1] if matches else None

def fabric_api_jar(version):
    hits = glob.glob(f"{HOME}/.gradle/caches/modules-2/files-2.1/net.fabricmc.fabric-api/fabric-api/{version}/*/fabric-api-{version}.jar")
    if hits:
        return hits[0]
    dest = os.path.join(ROOT, f"fabric-api-{version}.jar")
    return get(f"https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/{version}/fabric-api-{version}.jar", dest)

def prepare(loader, mc, mod_jar, port):
    fl = LOADERS.get(mc, LOADER)
    d = os.path.join(ROOT, f"{loader}-{mc}")
    shutil.rmtree(d, ignore_errors=True)
    os.makedirs(os.path.join(d, "mods"))
    if loader == "fabric":
        installer = json.load(urllib.request.urlopen("https://meta.fabricmc.net/v2/versions/installer"))[0]["version"]
        get(f"https://meta.fabricmc.net/v2/versions/loader/{mc}/{fl}/{installer}/server/jar",
            os.path.join(d, "server.jar"))
        shutil.copy(fabric_api_jar(FABRIC_API[mc]), os.path.join(d, "mods"))
        cmd = [JAVA, "-Xmx2G", EXPORT, "-jar", "server.jar", "nogui"]
        label = f"Fabric Loader {fl}, Fabric API {FABRIC_API[mc]}"
    else:
        nf = neoforge_version(mc)
        if nf is None:
            return None, None, f"no NeoForge build for {mc}"
        inst = get(f"https://maven.neoforged.net/releases/net/neoforged/neoforge/{nf}/neoforge-{nf}-installer.jar",
                   os.path.join(ROOT, f"neoforge-{nf}-installer.jar"))
        r = subprocess.run([JAVA, "-jar", inst, "--install-server", d], capture_output=True, text=True)
        if r.returncode != 0:
            return None, None, "NeoForge installer failed: " + r.stdout[-500:] + r.stderr[-500:]
        args = os.path.join(d, "libraries", "net", "neoforged", "neoforge", nf, "unix_args.txt")
        cmd = [JAVA, "-Xmx2G", EXPORT, "@" + args, "nogui"]
        label = f"NeoForge {nf}"
    shutil.copy(mod_jar, os.path.join(d, "mods"))
    open(os.path.join(d, "eula.txt"), "w").write("eula=true\n")
    open(os.path.join(d, "server.properties"), "w").write(
        f"online-mode=false\nserver-port={port}\nlevel-type=minecraft\\:flat\n"
        "spawn-protection=0\nsync-chunk-writes=false\n")
    return d, cmd, label

def config_ok(path):
    """The mod writes its default config at server start: plain right-click, end rod listed."""
    if not os.path.exists(path):
        return False
    text = open(path, errors="replace").read()
    return '"sneakToThrow": false' in text and "minecraft:end_rod" in text

def run(loader, mc, mod_jar, port):
    d, cmd, label = prepare(loader, mc, mod_jar, port)
    if d is None:
        return "SKIP", label
    log = open(os.path.join(d, "console.log"), "w")
    p = subprocess.Popen(cmd, cwd=d, stdin=subprocess.PIPE, stdout=log, stderr=subprocess.STDOUT, text=True)
    path = os.path.join(d, "console.log")
    def wait_for(pattern, seconds):
        end = time.time() + seconds
        while time.time() < end:
            if p.poll() is not None:
                return False
            if re.search(pattern, open(path, errors="replace").read()):
                return True
            time.sleep(1)
        return False
    ok = wait_for(r"Done \(\d", 400)
    if ok:
        # The summoned sand, TNT and block display tick through the mixed-in code (it does nothing for ones the mod didn't make).
        for line in ["throwableblocks", "summon minecraft:falling_block 0 -50 0 {BlockState:{Name:\"minecraft:sand\"}}",
                     "summon minecraft:tnt 4 -58 4 {fuse:40}",
                     "summon minecraft:block_display 2 -58 2 {block_state:{Name:\"minecraft:pointed_dripstone\"}}",
                     "save-all flush", "stop"]:
            p.stdin.write(line + "\n"); p.stdin.flush(); time.sleep(4)
    try:
        p.wait(120)
    except subprocess.TimeoutExpired:
        p.kill()
    text = open(path, errors="replace").read()
    checks = {
        "started": bool(re.search(r"Done \(\d", text)),
        "no /throwableblocks command": "Unknown or incomplete command" in text,
        "config file written": config_ok(os.path.join(d, "config", "throwable-blocks.json")),
        "sand, tnt and display summoned": text.count("Summoned new") >= 3,
        "clean stop": p.returncode == 0,
        # Skipped lines: netty is NeoForge's own log noise on Linux (kqueue is a macOS library);
        # Fernflower is the optional decompiler that the class export tries to load.
        "no mod errors": not re.search(r"(?i)(mixin apply failed|MixinTransformerError|InvalidInjectionException|NoSuchMethodError|NoSuchFieldError|NoClassDefFoundError|AbstractMethodError|IncompatibleClassChangeError|Exception in server tick loop|throwable.?blocks.*(error|exception)|(error|exception).*throwable.?blocks)",
                                        "\n".join(l for l in text.splitlines() if "netty" not in l and "Fernflower" not in l)),
    }
    exported = os.path.join(d, ".mixin.out", "class")
    missing = [c.rsplit("/", 1)[1] for c in HOOKED if not os.path.exists(os.path.join(exported, c + ".class"))]
    checks["hooks applied" + (" (missing " + ", ".join(missing) + ")" if missing else "")] = not missing
    failed = [k for k, v in checks.items() if not v]
    return ("PASS" if not failed else "FAIL: " + ", ".join(failed)), label

if __name__ == "__main__":
    os.makedirs(ROOT, exist_ok=True)
    jar = os.path.abspath(sys.argv[1])
    targets = sys.argv[2:] or [f"{l}:{m}" for l in ("fabric", "neoforge") for m in ("26.1", "26.1.1", "26.1.2", "26.2", "26.3", "26.4")]
    port = 25700
    for t in targets:
        loader, mc = t.split(":")
        port += 1
        try:
            result, label = run(loader, mc, jar, port)
        except Exception as e:
            result, label = "FAIL: " + repr(e)[:300], ""
        print(f"{loader:8} {mc:7} {result}   [{label}]", flush=True)
    print("ALLDONE", flush=True)
