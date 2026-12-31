#!/usr/bin/env bash
# Test only tiny public library fixtures and a synthetic 7z password fixture;
# no game, user archive, credentials or copyrighted RTP resources are bundled.
set -euo pipefail
cd "$(dirname "$0")/.."
: "${ECJ_JAR:?}"; : "${JSON_JAR:?}"
cache="$(mktemp -d)"
trap 'rm -rf "$cache"' EXIT
for path in com/github/junrar/junrar/8.1.2/junrar-8.1.2.jar net/lingala/zip4j/zip4j/2.11.6/zip4j-2.11.6.jar org/apache/commons/commons-compress/1.27.1/commons-compress-1.27.1.jar commons-io/commons-io/2.16.1/commons-io-2.16.1.jar org/apache/commons/commons-lang3/3.16.0/commons-lang3-3.16.0.jar org/tukaani/xz/1.10/xz-1.10.jar org/slf4j/slf4j-api/2.0.17/slf4j-api-2.0.17.jar; do
 curl -fsSL --retry 2 "https://repo.maven.apache.org/maven2/$path" -o "$cache/${path##*/}"
done
mkdir "$cache/fixtures"
base=https://raw.githubusercontent.com/junrar/junrar/v8.1.0/src/test/resources/com/github/junrar
for n in rar4.rar rar5.rar; do curl -fsSL --retry 2 "$base/$n" -o "$cache/fixtures/$n"; done
for n in rar4-encrypted-junrar.rar rar4-password-junrar.rar rar5-encrypted-junrar.rar rar5-password-junrar.rar; do curl -fsSL --retry 2 "$base/password/$n" -o "$cache/fixtures/$n"; done
(
 cd "$cache/fixtures"
 sha256sum -c <<'CHECK'
d8c3117434d142cfdb479ffd08c6239126f7805e0547907578a41b3740668735  rar4-encrypted-junrar.rar
6eaba6677e056caee5548669eed13ac932e6a8ac150d6c5c69ae95d23f002588  rar4-password-junrar.rar
91e21f4126181790429f5e5ecdefedae6d6883ed6b4b396fc94d4ed6b32c065a  rar4.rar
eedcde5498c9f7b7431b524b44f481184b08e64a7274a2f29d8b9d11850790b9  rar5-encrypted-junrar.rar
3fd635f8e1b880d10c1fea72ab3b2487309d8699dabb3869c3a3b489ec36ee92  rar5-password-junrar.rar
aaf1a7d974f302f181720280151053f15ef1119b13d2f7bf9fddf2163bbf1701  rar5.rar
CHECK
 printf 'Yuri encrypted archive fixture.\n' >yuri-fixture.txt
 printf '%s' 'N3q8ryccAAQNRN7nsAAAAAAAAAAvAAAAAAAAAPGC/AGON7tfxSdqB33AQzjVd2quDxGRQStsAiqYyHOHkzAKPMLiCmhkkiSduVdJFZFdo5fyyRMtVoMIOmkacm3kGncaGNPqc76hvNQZONhlKRL5PPwBmtYWc1F1ce7rf1lm0RBNmY2Ike8BNrEOAqttu3dfAy5PMPEDsIkbHbn0tzUZACEd+uVEP4t8Hpvdj5rePUjz1YtbEUmzXhCCSk6WPYNlMGx9XL2KgnXnUQf8/MMsNRcGMAEJgIAABwsBAAEkBvEHARJTDwdPS7I2XxZj0o7CbbURwpEMegoBvTo2gAAA' | base64 -d >protected.7z
 echo 'c3395c740c763d1716bd74e18f4b78ae534a865cc3192b49078f06cb68ca80ce  protected.7z' | sha256sum -c -
)
CP="build/test:$JSON_JAR:build/android-stubs.jar"
for jar in "$cache"/*.jar; do CP="$CP:$jar"; done
java -jar "$ECJ_JAR" -source 17 -target 17 -encoding UTF-8 -nowarn -cp "$CP" -d build/test src/main/java/yuri/vnsvault/vn/{ArchivePath,ArchivePasswordRequired,FastZipGameImport,EncryptedZipGameImport,RarGameImport,SevenZip,ApkGameImport,FilesUtil,ImportProgress}.java tests/ArchiveDecoderTest.java
java -Xmx512m -cp "$CP" yuri.vnsvault.vn.ArchiveDecoderTest "$cache/fixtures"
