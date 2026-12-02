# Isometric concept renders

Block-style pictures for `concept/new-basin-concepts.html`, drawn from the real terrain plan (`Terrain.plan`) and the
tree plan (`TreeShape`). Ground outside the basin and the biomes come from the preview's fakes (`Preview.fakeTop`,
`Preview.fakeBiomes`). Small trees, plants and block textures are not drawn.

```bash
javac --release 21 -d out src/main/java/forest/yggdrasil/{Noise,Basin,BasinLayout,TreeShape,Terrain}.java tools/preview/forest/yggdrasil/Preview.java tools/isoview/forest/yggdrasil/*.java
# Whole scene with the giant tree: pick = type:LOBED|center:LAKE|form:TWIN|style:STONE, k = blocks per cell, radius in blocks
java -cp out forest.yggdrasil.Scene 12345 center:LAKE lake.txt 4 600 && python tools/isoview/scene.py lake.txt lake.jpg 4.4
java -cp out forest.yggdrasil.Scene 12345 type:WINDING all.txt 10 1550 0 && python tools/isoview/scene.py all.txt all.jpg 3.6 3   # 3x height
# Close-ups at 1 block per cell (sea | pass | logs | creek), and the rim cross-section
java -cp out forest.yggdrasil.Dump 12345 sea 150 sea.txt 90 && python tools/isoview/render.py sea.txt sea.png 4.5 2.4 facefall
java -cp out forest.yggdrasil.Profile 12345 profile.txt && python tools/isoview/profile.py profile.txt profile.png
```

Pillow is needed. Labels inside the images are numbers only; Pillow without libraqm drops Thai tone marks, so the
Thai text lives in the page captions.
