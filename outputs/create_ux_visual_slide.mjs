import fs from "node:fs/promises";
import path from "node:path";
import { FileBlob, PresentationFile } from "@oai/artifact-tool";

const sourcePptx = "C:/Users/DOANH/OneDrive/Desktop/Bao-cao-bao-ve-DCMDJ-da-chinh.pptx";
const outputPptx = "C:/Users/DOANH/OneDrive/Desktop/DCMDJ/outputs/Bao-cao-bao-ve-DCMDJ-da-chinh-ux-visual.pptx";
const qaDir = "C:/Users/DOANH/OneDrive/Desktop/DCMDJ/outputs/ux-visual-slide-qa";

const colors = {
  bg: "#101114",
  cyan: "#28D7D5",
  orange: "#FF8A3D",
  panel: "#171A1F",
  text: "#F4F0E8",
  muted: "#A7AFBD",
  dim: "#6F7785",
  yellow: "#EAD84A",
  pink: "#F05A9D",
  green: "#55D07A",
};

function addText(slide, { name, text, left, top, width, height, fontSize, color = colors.text, bold = false, typeface = "Aptos", align = "left" }) {
  const shape = slide.shapes.add({
    name,
    geometry: "rect",
    position: { left, top, width, height },
    fill: "none",
    line: { style: "solid", fill: "none", width: 0 },
  });
  shape.text = text;
  shape.text.style = { fontSize, color, bold, typeface, alignment: align };
  return shape;
}

function addMiniText(slide, name, text, left, top, width, height, color, fontSize = 8, bold = false, align = "left") {
  return addText(slide, { name, text, left, top, width, height, color, fontSize, bold, align });
}

function addRect(slide, { name, left, top, width, height, fill, lineFill = "none", lineWidth = 0, geometry = "rect" }) {
  return slide.shapes.add({
    name,
    geometry,
    position: { left, top, width, height },
    fill,
    line: { style: "solid", fill: lineFill, width: lineWidth },
  });
}

function drawLibraryVisual(slide, left, top, accent) {
  addRect(slide, { name: "ux-visual-a-phone", left, top, width: 168, height: 112, fill: "#101318", lineFill: "#323944", lineWidth: 1 });
  addRect(slide, { name: "ux-visual-a-search", left: left + 14, top: top + 12, width: 140, height: 16, fill: "#1F2630", lineFill: "#38414E", lineWidth: 1 });
  addMiniText(slide, "ux-visual-a-search-text", "Search track", left + 22, top + 13, 90, 14, colors.muted);
  addMiniText(slide, "ux-visual-a-add", "+ ADD", left + 117, top + 13, 34, 12, accent, 8, true, "right");
  for (let i = 0; i < 4; i += 1) {
    const y = top + 38 + i * 17;
    addRect(slide, { name: `ux-visual-a-row-${i}`, left: left + 14, top: y, width: 140, height: 12, fill: i === 1 ? "#172D31" : "#181E26", lineFill: "#242B35", lineWidth: 1 });
    addRect(slide, { name: `ux-visual-a-dot-${i}`, left: left + 20, top: y + 3, width: 6, height: 6, fill: i === 1 ? accent : colors.dim, geometry: "ellipse" });
    addMiniText(slide, `ux-visual-a-track-${i}`, i === 1 ? "128 BPM  Am" : "track", left + 34, y + 1, 72, 10, i === 1 ? accent : colors.muted, 7, i === 1);
  }
}

function drawWaveformVisual(slide, left, top, accent) {
  addRect(slide, { name: "ux-visual-b-screen", left, top, width: 168, height: 112, fill: "#101318", lineFill: "#323944", lineWidth: 1 });
  addRect(slide, { name: "ux-visual-b-playhead", left: left + 82, top: top + 14, width: 2, height: 84, fill: "#F4F0E8" });
  for (let row = 0; row < 2; row += 1) {
    const y = top + 26 + row * 44;
    addMiniText(slide, `ux-visual-b-deck-${row}`, row === 0 ? "DECK A" : "DECK B", left + 12, y - 15, 50, 10, row === 0 ? colors.cyan : accent, 7, true);
    for (let i = 0; i < 12; i += 1) {
      const h = [11, 18, 8, 23, 14, 28, 10, 20, 13, 24, 9, 16][i];
      const x = left + 18 + i * 11;
      addRect(slide, { name: `ux-visual-b-bar-${row}-${i}`, left: x, top: y + (30 - h) / 2, width: 5, height: h, fill: row === 0 ? colors.cyan : accent });
    }
    addRect(slide, { name: `ux-visual-b-cue-${row}`, left: left + 117, top: y + 10, width: 9, height: 9, fill: colors.yellow, geometry: "ellipse" });
  }
}

function drawMixerVisual(slide, left, top, accent) {
  addRect(slide, { name: "ux-visual-c-board", left, top, width: 168, height: 112, fill: "#101318", lineFill: "#323944", lineWidth: 1 });
  addRect(slide, { name: "ux-visual-c-deck-a", left: left + 14, top: top + 16, width: 52, height: 42, fill: "#181E26", lineFill: colors.cyan, lineWidth: 1 });
  addRect(slide, { name: "ux-visual-c-deck-b", left: left + 102, top: top + 16, width: 52, height: 42, fill: "#181E26", lineFill: accent, lineWidth: 1 });
  addRect(slide, { name: "ux-visual-c-play-a", left: left + 24, top: top + 29, width: 12, height: 12, fill: colors.green, geometry: "ellipse" });
  addRect(slide, { name: "ux-visual-c-cue-a", left: left + 43, top: top + 29, width: 12, height: 12, fill: colors.yellow, geometry: "ellipse" });
  addRect(slide, { name: "ux-visual-c-play-b", left: left + 112, top: top + 29, width: 12, height: 12, fill: colors.green, geometry: "ellipse" });
  addRect(slide, { name: "ux-visual-c-sync-b", left: left + 131, top: top + 29, width: 12, height: 12, fill: accent, geometry: "ellipse" });
  addRect(slide, { name: "ux-visual-c-cross-track", left: left + 34, top: top + 78, width: 100, height: 4, fill: "#38414E" });
  addRect(slide, { name: "ux-visual-c-cross-thumb", left: left + 79, top: top + 72, width: 14, height: 14, fill: "#F4F0E8", geometry: "ellipse" });
  addMiniText(slide, "ux-visual-c-filter", "FILTER / SYNC", left + 47, top + 88, 80, 12, accent, 8, true, "center");
}

function drawFxVisual(slide, left, top, accent) {
  addRect(slide, { name: "ux-visual-d-panel", left, top, width: 168, height: 112, fill: "#101318", lineFill: "#323944", lineWidth: 1 });
  const labels = ["FX1", "ECHO", "GATE", "REC"];
  for (let i = 0; i < 4; i += 1) {
    const x = left + 16 + (i % 2) * 70;
    const y = top + 18 + Math.floor(i / 2) * 38;
    addRect(slide, { name: `ux-visual-d-pad-${i}`, left: x, top: y, width: 52, height: 28, fill: i === 3 ? "#2A171A" : "#251A2A", lineFill: i === 3 ? "#FF4D5E" : accent, lineWidth: 1 });
    addMiniText(slide, `ux-visual-d-label-${i}`, labels[i], x + 5, y + 8, 42, 10, i === 3 ? "#FF6B78" : accent, 7, true, "center");
  }
  addRect(slide, { name: "ux-visual-d-wave", left: left + 22, top: top + 91, width: 124, height: 3, fill: "#38414E" });
  for (let i = 0; i < 6; i += 1) {
    addRect(slide, { name: `ux-visual-d-pulse-${i}`, left: left + 26 + i * 20, top: top + 84 - (i % 2) * 5, width: 5, height: 16 + (i % 2) * 8, fill: i === 5 ? "#FF6B78" : accent });
  }
}

function visualCard(slide, index, title, feature, result, accent, left, top, drawVisual) {
  const label = ["A", "B", "C", "D"][index - 1] ?? String(index);
  addRect(slide, { name: `ux-card-${index}`, left, top, width: 548, height: 176, fill: colors.panel, lineFill: "#2A3038", lineWidth: 1 });
  addRect(slide, { name: `ux-card-${index}-accent`, left, top, width: 6, height: 176, fill: accent });
  drawVisual(slide, left + 24, top + 34, accent);
  addText(slide, { name: `ux-card-${index}-num`, text: label, left: left + 24, top: top + 10, width: 54, height: 28, fontSize: 18, color: accent, bold: true });
  addText(slide, { name: `ux-card-${index}-title`, text: title, left: left + 210, top: top + 26, width: 300, height: 34, fontSize: 21, color: colors.text, bold: true });
  addText(slide, { name: `ux-card-${index}-feature`, text: feature, left: left + 210, top: top + 72, width: 300, height: 24, fontSize: 17, color: accent, bold: true });
  addText(slide, { name: `ux-card-${index}-result`, text: result, left: left + 210, top: top + 108, width: 304, height: 42, fontSize: 16, color: colors.muted });
}

async function saveBlob(filePath, blob) {
  await fs.mkdir(path.dirname(filePath), { recursive: true });
  await fs.writeFile(filePath, Buffer.from(await blob.arrayBuffer()));
}

const presentation = await PresentationFile.importPptx(await FileBlob.load(sourcePptx));
const sourceSlide = presentation.slides.items[7];
const slide = sourceSlide.duplicate();

for (const image of [...slide.images.items]) {
  slide.images.deleteById(image.id);
}

for (const shape of [...slide.shapes.items]) {
  const name = shape.name || "";
  const pos = shape.position || {};
  const keep =
    name === "Rectangle 1" ||
    name === "Rectangle 2" ||
    name === "Rectangle 3" ||
    name === "kicker-1-marker" ||
    name === "kicker-1-label" ||
    (pos.left === 64 && pos.top === 88) ||
    (pos.left === 1165 && pos.top === 676);
  if (!keep) {
    slide.shapes.deleteById(shape.id);
  }
}

for (const shape of slide.shapes.items) {
  if (shape.name === "kicker-1-label") {
    shape.text = "TRẢI NGHIỆM NGƯỜI DÙNG";
    shape.text.style = { fontSize: 15, color: colors.muted, bold: true, typeface: "Aptos" };
  }
  if (shape.position?.left === 64 && shape.position?.top === 88) {
    shape.text = "Mô tả nghiệp vụ bằng hình ảnh trực quan.";
    shape.text.style = { fontSize: 40, color: colors.text, bold: true, typeface: "Aptos Display" };
  }
  if (shape.position?.left === 1165 && shape.position?.top === 676) {
    shape.text = "09";
    shape.text.style = { fontSize: 14, color: colors.muted, typeface: "Aptos", alignment: "right" };
  }
}

addText(slide, {
  name: "ux-thesis",
  text: "Nhìn theo luồng thao tác: chọn nhạc -> đọc track -> mix live -> tạo FX và ghi âm.",
  left: 64,
  top: 174,
  width: 1110,
  height: 50,
  fontSize: 18,
  color: colors.muted,
});

visualCard(slide, 1, "Chuẩn bị thư viện nhạc", "Library + Add Track", "Tìm bài, thấy BPM/key, chọn cặp track phù hợp.", colors.cyan, 64, 232, drawLibraryVisual);
visualCard(slide, 2, "Nạp và định hướng track", "Waveform + Beat grid", "Nhìn intro/drop/phrase, đặt cue và seek chính xác.", colors.orange, 668, 232, drawWaveformVisual);
visualCard(slide, 3, "Biểu diễn live", "CUE / PLAY / SYNC", "Điều khiển 2 deck, giữ nhịp và chuyển bài mượt.", colors.green, 64, 450, drawMixerVisual);
visualCard(slide, 4, "Tạo màu và xuất bản", "Pad FX + Recording", "Nhấn FX theo BPM, ghi âm WAV và lưu bản mix.", colors.pink, 668, 450, drawFxVisual);

for (let i = 0; i < presentation.slides.items.length; i += 1) {
  const pageText = String(i + 1).padStart(2, "0");
  for (const shape of presentation.slides.items[i].shapes.items) {
    const pos = shape.position || {};
    const isPageMarker =
      pos.left >= 1100 &&
      pos.top >= 650 &&
      pos.width <= 100 &&
      pos.height <= 40 &&
      typeof shape.text?.toString === "function";
    if (isPageMarker) {
      shape.text = pageText;
      shape.text.style = { fontSize: 14, color: colors.muted, typeface: "Aptos", alignment: "right" };
    }
  }
}

const pptx = await PresentationFile.exportPptx(presentation);
await pptx.save(outputPptx);

await fs.mkdir(qaDir, { recursive: true });
const latest = await PresentationFile.importPptx(await FileBlob.load(outputPptx));
const newSlide = latest.slides.items[8];
await saveBlob(path.join(qaDir, "slide-09.png"), await latest.export({ slide: newSlide, format: "png", scale: 1 }));
await saveBlob(path.join(qaDir, "montage.png"), await latest.export({ format: "png", montage: true, scale: 0.5 }));
const layout = await newSlide.export({ format: "layout" });
await fs.writeFile(path.join(qaDir, "slide-09.layout.json"), await layout.text(), "utf8");

console.log(JSON.stringify({ outputPptx, qaDir, slideCount: latest.slides.items.length }, null, 2));
