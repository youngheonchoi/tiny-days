/** Ignore almost invisible export noise; keep visible shadows and foot pixels. */
export function bottomPadding(pixels: Uint8ClampedArray, width: number, height: number): number {
    for (let y = height - 1; y >= 0; y--) {
        for (let x = 0; x < width; x++) {
            if (pixels[(y * width + x) * 4 + 3] >= 8) return height - y - 1;
        }
    }
    // Empty frames must not shift the remaining animation or move outside the canvas.
    return height;
}

/** One shared baseline per clip preserves the artist's walk-cycle bobbing. */
export function clipBottomPadding(paddings: number[], frameHeight: number): number {
    const visible = paddings.filter(padding => padding < frameHeight);
    return visible.length ? Math.min(...visible) : 0;
}
