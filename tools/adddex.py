"""Puts classes.dex into the apk aapt2 linked. Two lines of zip work, no Gradle."""
import sys
import zipfile

out = sys.argv[1]
with zipfile.ZipFile(out + "/unsigned.apk", "a", zipfile.ZIP_DEFLATED) as apk:
    apk.write(out + "/dex/classes.dex", "classes.dex")
