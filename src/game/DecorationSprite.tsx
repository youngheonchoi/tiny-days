import {useEffect, useRef} from 'react';
import type {FloorTile} from './FarmFloor';

export default function DecorationSprite({sprite}: { sprite: FloorTile }) {
    const ref = useRef<HTMLCanvasElement>(null);
    useEffect(() => {
        const canvas = ref.current;
        if (!canvas || !sprite.imageDataUrl || !sprite.frameWidth || !sprite.frameHeight) return;
        const context = canvas.getContext('2d');
        if (!context) return;
        const image = new Image();
        const width = sprite.frameWidth, height = sprite.frameHeight;
        const count = sprite.frameCount || 1;
        canvas.width = width;
        canvas.height = height;
        context.imageSmoothingEnabled = false;
        let frame = 0, last = -1, disposed = false;
        const started = performance.now();

        function draw(time: number) {
            if (disposed) return;
            const index = Math.floor((time - started) * (sprite.fps || 1) / 1000) % count;
            if (index !== last) {
                const columns = Math.floor(image.naturalWidth / width);
                const source = index + (sprite.startFrame || 0);
                context!.clearRect(0, 0, width, height);
                context!.drawImage(image, (source % columns) * width, Math.floor(source / columns) * height, width, height, 0, 0, width, height);
                last = index;
            }
            if (count > 1) frame = requestAnimationFrame(draw);
        }

        image.onload = () => draw(performance.now());
        image.src = sprite.imageDataUrl;
        return () => {
            disposed = true;
            image.onload = null;
            cancelAnimationFrame(frame);
        };
    }, [sprite]);
    return <canvas ref={ref} style={{width: '100%', height: '100%', imageRendering: 'pixelated', display: 'block'}}/>;
}
