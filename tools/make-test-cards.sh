#!/usr/bin/env bash
# Builds the FAT test cards the unit tests run on, from the systems' own repositories.
# Needs: git, sfdisk, mkfs.vfat, mtools, xz, gzip, zip, python3 (py7zr).
# Then: TEST_CARDS=$PWD/testcards ./gradlew testReleaseUnitTest
set -euo pipefail
out=${1:-testcards}; mkdir -p "$out"; cd "$out"
[ -d arkos4clone ] || git clone -q --depth 1 https://github.com/lcdyk0517/arkos4clone.git
[ -d darkosen ] || git clone -q --depth 1 https://github.com/djparentx/dArkOSen-R36S.git darkosen
cp arkos4clone/dtbTools/internal/console/config.go .
mk() { # name srcdir fatbits
  rm -f "$1.img"; truncate -s 300M "$1.img"
  printf 'label: dos\nstart=2048, size=409600, type=c\n' | sfdisk -q "$1.img"
  dd if=/dev/zero of=p.img bs=1M count=200 status=none
  mkfs.vfat -F "$3" -n BOOT p.img >/dev/null
  mcopy -s -i p.img "$2"/* ::/
  dd if=p.img of="$1.img" bs=512 seek=2048 conv=notrunc status=none; rm p.img
}
mk clone arkos4clone/boot/dArkOS 32
mk darkosen darkosen/boot 32
mkdir -p rk/extlinux rk/overlays zy/overlays
printf 'LABEL ROCKNIX\n  LINUX /KERNEL\n  FDTDIR /\n  ## FDT: comment\n  # FDT /your.dtb\n  FDTOVERLAYS /overlays/mipi-panel.dtbo\n  APPEND boot=x\n' > rk/extlinux/extlinux.conf
sed '/##/d;s|^.* FDT .*$|  FDT /rk3326-gameconsole-r36s.dtb|' rk/extlinux/extlinux.conf > rk/extlinux/extlinux.conf.r36s
echo k > rk/KERNEL; echo o > rk/overlays/mipi-panel.dtbo
printf '# R36S boot options\r\n# Pick a panel:\r\n#zy_panel=4\r\nzy_panel=0\r\nother=1\r\n' > zy/r36s-boot.txt
for p in 0 1 2 3 4 4v22; do echo $p > zy/overlays/panel-$p.dtbo; done
mk rocknix rk 16; mk zyper zy 16
head -c 12M /dev/urandom > small.img; head -c 4M /dev/zero >> small.img
xz -kf small.img; gzip -kf small.img; rm -f small.img.zip; zip -q small.img.zip small.img
python3 -c "import py7zr; z=py7zr.SevenZipFile('small.img.7z','w'); z.write('small.img','small.img'); z.close()"
rm -f small.img.7z.0*; split -b 5M --numeric-suffixes=1 -a 3 small.img.7z small.img.7z.
echo "Test cards ready in $PWD"
