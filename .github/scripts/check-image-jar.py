"""Refuse to publish unexpected application settings or env files."""
from pathlib import PurePosixPath
import re
import sys
from zipfile import ZipFile

profile, jar = sys.argv[1:]
if profile not in ("dev", "prod"):
    sys.exit("Invalid profile")
expected = "BOOT-INF/classes/application-" + profile + ".yml"
with ZipFile(jar) as package:
    configs = []
    for path in package.namelist():
        name = PurePosixPath(path).name.lower()
        if re.search(r"(?:^|\.)env(?:\.|$)", name) or name.endswith((".pem", ".p12", ".key", ".jks")):
            sys.exit("Unexpected private file in the application package")
        if re.fullmatch(r"application(?:[-.].*)?\.(?:ya?ml|properties)", name):
            configs.append(path)
    if configs != [expected]:
        sys.exit("Unexpected application configuration in the image")
    settings = package.read(expected).decode("utf-8")
    for key in ("url", "username", "password"):
        values = re.findall(r"(?m)^[ \t]*" + key + r":[ \t]*(.*)$", settings)
        if values != ["${" + profile.upper() + "_DB_" + key.upper() + "}"]:
            sys.exit("Database settings must be runtime placeholders")
    if "jdbc:" in settings.lower():
        sys.exit("Unexpected JDBC URL in the image")
