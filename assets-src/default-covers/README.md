# Default album covers (encoded)

These are the user's 7 default album cover images, stored base64-encoded
because the upload path used to place them here is text-only. They are
exact byte copies of the originals (verify with the SHA-256 list below).

## First step for the coding agent

Decode every file into the app assets and commit the decoded binaries:

```sh
mkdir -p app/src/main/assets/covers
for f in assets-src/default-covers/cover-*.jpg.b64; do
  base64 -d "$f" > "app/src/main/assets/covers/$(basename "$f" .b64)"
done
# cover-01 and cover-03 are split into .partNN chunks (upload size limit):
cat assets-src/default-covers/cover-01.jpg.b64.part* | base64 -d > app/src/main/assets/covers/cover-01.jpg
cat assets-src/default-covers/cover-03.jpg.b64.part* | base64 -d > app/src/main/assets/covers/cover-03.jpg
```

Then assign covers deterministically to albums/songs, crop square with
cover-fit (never stretch), extract the ambient palette + blur from the
assigned cover, and generate skill-based gradients only for songs with
no cover. Total library: 50 songs across all sections combined.

## SHA-256 of decoded files

- `cover-01.jpg` — 4a8d1567f88cfd6d48bd2aa82f5743ba1e8b0b4204b8f695b25dfb6811516eaa — 2102779 bytes — original `IMG_20261208_172735_049.jpg`
- `cover-02.jpg` — 4063a1a18c0ac7304e2295f475e612d18f580b3d12b851373eaa54f2bb950fe1 — 110502 bytes — original `IMG_20261208_172735_232.jpg`
- `cover-03.jpg` — aaa518564c2a5fa68b2d540d50769586b4fcd2c6e7665809cc3e9e5077630243 — 1028942 bytes — original `IMG_20261208_172735_256.jpg`
- `cover-04.jpg` — aedd889c5d1439b3c0ed5a177d2217cb7d7dbc42224b4fd559b06dd25b4b0276 — 257878 bytes — original `IMG_20261208_172735_445.jpg`
- `cover-05.jpg` — 8973b73744e0947f9d6e2eb2ce2146e91596259d1923d4ffa0341bf9f89d4545 — 358664 bytes — original `IMG_20261208_172735_800.jpg`
- `cover-06.jpg` — a1860a2ce1a9890ccaddd8f33fc01bd463424cfb5eae4f580c8a088af894d673 — 252586 bytes — original `IMG_20261208_172735_804.jpg`
- `cover-07.jpg` — bf1051fb4074f29256976b73102846d33574b61075bea1b3cf4263a9f256b1a0 — 260522 bytes — original `IMG_20261208_172735_900.jpg`
