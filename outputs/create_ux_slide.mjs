import fs from "node:fs/promises";
import path from "node:path";
import { FileBlob, PresentationFile } from "@oai/artifact-tool";

const sourcePptx = "C:/Users/DOANH/OneDrive/Desktop/Bao-cao-bao-ve-DCMDJ-da-chinh.pptx";
const outputPptx = "C:/Users/DOANH/OneDrive/Desktop/DCMDJ/outputs/Bao-cao-bao-ve-DCMDJ-da-chinh-ux.pptx";
const qaDir = "C:/Users/DOANH/OneDrive/Desktop/DCMDJ/outputs/ux-slide-qa";

const colors = {
  bg: "#101114",
  cyan: "#28D7D5",
  orange: "#FF8A3D",
  panel: "#171A1F",
  panel2: "#1D2229",
  text: "#F4F0E8",
  muted: "#A7AFBD",
  dim: "#6F7785",
  yellow: "#EAD84A",
  pink: "#F05A9D",
  green: "#55D07A",
  blue: "#55A7FF",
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
  shape.text.style = {
    fontSize,
    color,
    bold,
    typeface,
    alignment: align,
  };
  return shape;
}

function addRect(slide, { name, left, top, width, height, fill, lineFill = "none", lineWidth = 0 }) {
  return slide.shapes.add({
    name,
    geometry: "rect",
    position: { left, top, width, height },
    fill,
    line: { style: "solid", fill: lineFill, width: lineWidth },
  });
}

function card(slide, index, title, feature, why, accent, left, top) {
  const label = ["A", "B", "C", "D"][index - 1] ?? String(index);
  addRect(slide, {
    name: `ux-card-${index}`,
    left,
    top,
    width: 548,
    height: 165,
    fill: colors.panel,
    lineFill: "#2A3038",
    lineWidth: 1,
  });
  addRect(slide, {
    name: `ux-card-${index}-accent`,
    left,
    top,
    width: 6,
    height: 165,
    fill: accent,
  });
  addText(slide, {
    name: `ux-card-${index}-num`,
    text: label,
    left: left + 24,
    top: top + 20,
    width: 54,
    height: 28,
    fontSize: 18,
    color: accent,
    bold: true,
  });
  addText(slide, {
    name: `ux-card-${index}-title`,
    text: title,
    left: left + 84,
    top: top + 18,
    width: 420,
    height: 34,
    fontSize: 20,
    color: colors.text,
    bold: true,
  });
  addText(slide, {
    name: `ux-card-${index}-feature`,
    text: feature,
    left: left + 24,
    top: top + 66,
    width: 500,
    height: 30,
    fontSize: 17,
    color: accent,
    bold: true,
  });
  addText(slide, {
    name: `ux-card-${index}-why`,
    text: why,
    left: left + 24,
    top: top + 102,
    width: 492,
    height: 48,
    fontSize: 16,
    color: colors.muted,
  });
}

async function saveBlob(filePath, blob) {
  await fs.mkdir(path.dirname(filePath), { recursive: true });
  await fs.writeFile(filePath, Buffer.from(await blob.arrayBuffer()));
}

const presentation = await PresentationFile.importPptx(await FileBlob.load(sourcePptx));
const sourceSlide = presentation.slides.items[7];
const slide = sourceSlide.duplicate();

// Keep the template chrome from slide 8 and replace the content area.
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
    shape.text = "Dùng tính năng tốt nhất theo từng nghiệp vụ.";
    shape.text.style = { fontSize: 40, color: colors.text, bold: true, typeface: "Aptos Display" };
  }
  if (shape.position?.left === 1165 && shape.position?.top === 676) {
    shape.text = "09";
    shape.text.style = { fontSize: 14, color: colors.muted, typeface: "Aptos", alignment: "right" };
  }
}

addText(slide, {
  name: "ux-thesis",
  text: "Mục tiêu UX: giảm số thao tác khi chuẩn bị nhạc, giữ điều khiển live trong một màn hình, và cho phản hồi âm thanh tức thì khi mix.",
  left: 64,
  top: 185,
  width: 1110,
  height: 50,
  fontSize: 18,
  color: colors.muted,
});

card(
  slide,
  1,
  "Chuẩn bị thư viện nhạc",
  "Library + SAF Add Track + BPM/Key nền",
  "Người dùng thêm bài, tìm nhanh, thấy BPM/key tự cập nhật để chọn cặp bài phù hợp trước khi lên deck.",
  colors.cyan,
  64,
  265,
);

card(
  slide,
  2,
  "Nạp và định hướng track",
  "Dual waveform + beat grid + hot cue",
  "Waveform tổng quan và waveform chính giúp đọc intro/drop/phrase, đặt cue và seek chính xác theo cấu trúc bài.",
  colors.orange,
  668,
  265,
);

card(
  slide,
  3,
  "Biểu diễn live",
  "CUE/PLAY/SYNC + vertical wave + filter mix",
  "Hai deck landscape, sync pha liên tục, CUE chuẩn CDJ và filter/crossfader giúp thao tác nhanh trong lúc đang phát.",
  colors.green,
  64,
  460,
);

card(
  slide,
  4,
  "Tạo màu và xuất bản",
  "Pad FX / Combo FX + recording WAV",
  "FX press-hold theo BPM cho phản hồi tức thì; ghi âm mix và lưu ra thiết bị để hoàn tất phiên biểu diễn.",
  colors.pink,
  668,
  460,
);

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
