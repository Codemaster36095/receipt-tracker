// Generates launcher PNG icons for the APK (no dependencies).
import fs from "node:fs";
import path from "node:path";
import zlib from "node:zlib";

const ROOT = process.cwd();

const CRC_TABLE = (() => {
  const table = new Uint32Array(256);
  for (let n = 0; n < 256; n += 1) {
    let c = n;
    for (let k = 0; k < 8; k += 1) c = c & 1 ? 0xedb88320 ^ (c >>> 1) : c >>> 1;
    table[n] = c >>> 0;
  }
  return table;
})();

function crc32(buffer) {
  let c = 0xffffffff;
  for (const byte of buffer) c = CRC_TABLE[(c ^ byte) & 0xff] ^ (c >>> 8);
  return (c ^ 0xffffffff) >>> 0;
}

function chunk(type, data) {
  const length = Buffer.alloc(4);
  length.writeUInt32BE(data.length, 0);
  const body = Buffer.concat([Buffer.from(type, "ascii"), data]);
  const crc = Buffer.alloc(4);
  crc.writeUInt32BE(crc32(body), 0);
  return Buffer.concat([length, body, crc]);
}

function encodePng(width, height, rgba) {
  const split = Buffer.alloc((width * 4 + 1) * height);
  for (let y = 0; y < height; y += 1) {
    split[y * (width * 4 + 1)] = 0;
    rgba.copy(split, y * (width * 4 + 1) + 1, y * width * 4, (y + 1) * width * 4);
  }
  const ihdr = Buffer.alloc(13);
  ihdr.writeUInt32BE(width, 0);
  ihdr.writeUInt32BE(height, 4);
  ihdr[8] = 8;
  ihdr[9] = 6;
  return Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk("IHDR", ihdr),
    chunk("IDAT", zlib.deflateSync(split, { level: 9 })),
    chunk("IEND", Buffer.alloc(0)),
  ]);
}

function insideRoundedRect(px, py, x, y, w, h, r) {
  if (px < x || py < y || px > x + w || py > y + h) return false;
  const cx = Math.min(Math.max(px, x + r), x + w - r);
  const cy = Math.min(Math.max(py, y + r), y + h - r);
  return (px - cx) ** 2 + (py - cy) ** 2 <= r * r;
}

function distanceToSegment(px, py, ax, ay, bx, by) {
  const dx = bx - ax;
  const dy = by - ay;
  const t = Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / (dx * dx + dy * dy)));
  return Math.hypot(px - (ax + t * dx), py - (ay + t * dy));
}

function renderIcon(size) {
  const purple = [0x67, 0x50, 0xa4];
  const white = [255, 255, 255];
  const rgba = Buffer.alloc(size * size * 4);
  const scale = (size * 0.86) / 64;
  const offset = (size - 64 * scale) / 2;

  for (let y = 0; y < size; y += 1) {
    for (let x = 0; x < size; x += 1) {
      const index = (y * size + x) * 4;
      // Full-bleed purple background (launchers apply their own mask).
      let r = purple[0];
      let g = purple[1];
      let b = purple[2];

      const ux = (x + 0.5 - offset) / scale;
      const uy = (y + 0.5 - offset) / scale;

      if (insideRoundedRect(ux, uy, 17, 11, 30, 42, 4)) {
        r = white[0];
        g = white[1];
        b = white[2];
      }
      const lines = [
        [24, 21, 40, 21],
        [24, 28, 40, 28],
        [24, 35, 34, 35],
      ];
      for (const [ax, ay, bx, by] of lines) {
        if (distanceToSegment(ux, uy, ax, ay, bx, by) <= 1.9) {
          r = purple[0];
          g = purple[1];
          b = purple[2];
        }
      }
      rgba[index] = r;
      rgba[index + 1] = g;
      rgba[index + 2] = b;
      rgba[index + 3] = 255;
    }
  }
  return encodePng(size, size, rgba);
}

const buckets = [
  ["mdpi", 48],
  ["hdpi", 72],
  ["xhdpi", 96],
  ["xxhdpi", 144],
  ["xxxhdpi", 192],
];

for (const [bucket, size] of buckets) {
  const dir = path.join(ROOT, "res", `mipmap-${bucket}`);
  fs.mkdirSync(dir, { recursive: true });
  fs.writeFileSync(path.join(dir, "ic_launcher.png"), renderIcon(size));
  console.log(`mipmap-${bucket}/ic_launcher.png (${size}px)`);
}
