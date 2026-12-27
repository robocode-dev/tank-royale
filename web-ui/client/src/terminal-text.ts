/** A color of the palette in its standard order, or one the text gives itself, such as `#0080ff`. */
export type TerminalColor = number | string;

export interface TerminalStyle {
  color?: TerminalColor;
  background?: TerminalColor;
  isBold?: boolean;
  isItalic?: boolean;
  isUnderlined?: boolean;
}

export interface StyledText extends TerminalStyle {
  text: string;
}

const ESCAPE_CODE = /\x1b\[([\d;]*)m/g;

/**
 * Splits text with terminal codes for colors and styles into lines of styled text, by the same rules as `AnsiLineParser`
 * in the Swing client. Codes that are not supported are ignored.
 */
export function terminalLines(text: string): StyledText[][] {
  const lines: StyledText[][] = [];
  let line: StyledText[] = [];
  let style: TerminalStyle = {};
  const add = (piece: string) => {
    piece.replaceAll('\r', '').split('\n').forEach((part, index) => {
      if (index) {
        lines.push(line);
        line = [];
      }
      if (!part) return;
      const last = line.at(-1);
      if (last && isSame(last, style)) last.text += part;
      else line.push({text: part, ...style});
    });
  };
  let start = 0;
  for (const code of text.matchAll(ESCAPE_CODE)) {
    add(text.slice(start, code.index));
    style = changed(style, code[1]!.split(';').map(Number));
    start = code.index + code[0].length;
  }
  add(text.slice(start));
  if (line.length) lines.push(line);
  return lines;
}

const STYLE_KEYS = ['color', 'background', 'isBold', 'isItalic', 'isUnderlined'] as const;
const isSame = (one: TerminalStyle, other: TerminalStyle) => STYLE_KEYS.every(key => one[key] === other[key]);

function changed(before: TerminalStyle, codes: number[]): TerminalStyle {
  let style = {...before};
  while (codes.length) {
    const code = codes.shift()!;
    if (code === 0) style = {};
    else if (code === 1) style.isBold = true;
    else if (code === 2 || code === 21 || code === 22) delete style.isBold;
    else if (code === 3) style.isItalic = true;
    else if (code === 23) delete style.isItalic;
    else if (code === 4) style.isUnderlined = true;
    else if (code === 24) delete style.isUnderlined;
    else if (code === 38) style.color = extendedColor(codes) ?? style.color;
    else if (code === 39) delete style.color;
    else if (code === 48) style.background = extendedColor(codes) ?? style.background;
    else if (code === 49) delete style.background;
    else if (code >= 30 && code <= 37) style.color = code - 30;
    else if (code >= 90 && code <= 97) style.color = code - 82;
    else if (code >= 40 && code <= 47) style.background = code - 40;
    else if (code >= 100 && code <= 107) style.background = code - 92;
  }
  return style;
}

/** Reads a color of 8 bits (5;n) or 24 bits (2;r;g;b). */
function extendedColor(codes: number[]): TerminalColor | undefined {
  const next = () => Math.min(255, codes.shift() ?? 0);
  switch (codes.shift()) {
    case 5: {
      const color = next();
      if (color < 16) return color;
      if (color >= 232) return hex(...Array<number>(3).fill((color - 232) * 10 + 13));
      const cube = color - 16;
      return hex(Math.floor(cube / 36) * 51, Math.floor(cube / 6) % 6 * 51, cube % 6 * 51);
    }
    case 2:
      return hex(next(), next(), next());
    default:
      return undefined;
  }
}

const hex = (...parts: number[]) => `#${parts.map(part => part.toString(16).padStart(2, '0')).join('')}`;
