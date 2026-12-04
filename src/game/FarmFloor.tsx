import {useEffect, useRef} from 'react';

export type FloorTile = {
    startFrame?: number;
    imageDataUrl: string | null;
    imageWidth: number | null;
    frameWidth: number | null;
    frameHeight: number | null;
    frameCount: number | null;
    fps: number | null;
};

export default function FarmFloor({tile}: { tile: FloorTile }) {
    const canvasRef = useRef<HTMLCanvasElement>(null);
    useEffect(() => {
        const canvas = canvasRef.current;
        if (!canvas || !tile.imageDataUrl) return;
        const context = canvas.getContext('2d');
        if (!context) return;
        const image = new Image();
        const frame = document.createElement('canvas');
        const width = tile.frameWidth || 64;
        const height = tile.frameHeight || 1;
        const count = tile.frameCount || 1;
        frame.width = width;
        frame.height = height;
        const frameContext = frame.getContext('2d');
        if (!frameContext) return;
        let disposed = false;
        let animation = 0;
        let currentFrame = 0;
        let lastFrame = -1;
        const startedAt = performance.now();
        const draw = () => {
            if (!image.complete || !image.naturalWidth) return;
            const columns = Math.floor(image.width / width);
            frameContext.clearRect(0, 0, width, height);
            frameContext.drawImage(image, (currentFrame % columns) * width, Math.floor(currentFrame / columns) * height, width, height, 0, 0, width, height);
            const displayWidth = canvas.clientWidth;
            const ratio = window.devicePixelRatio || 1;
            canvas.width = Math.ceil(displayWidth * ratio);
            canvas.height = Math.ceil(height * ratio);
            context.setTransform(ratio, 0, 0, ratio, 0, 0);
            context.imageSmoothingEnabled = false;
            const pattern = context.createPattern(frame, 'repeat-x');
            if (pattern) {
                context.fillStyle = pattern;
                context.fillRect(0, 0, displayWidth, height);
            }
        };
        const animate = (time: number) => {
            if (disposed) return;
            currentFrame = Math.floor((time - startedAt) * (tile.fps || 1) / 1000) % count;
            if (currentFrame !== lastFrame) {
                draw();
                lastFrame = currentFrame;
            }
            animation = requestAnimationFrame(animate);
        };
        const observer = new ResizeObserver(draw);
        observer.observe(canvas);
        image.onload = () => {
            if (disposed) return;
            draw();
            if (count > 1) animation = requestAnimationFrame(animate);
        };
        image.src = tile.imageDataUrl;
        return () => {
            disposed = true;
            observer.disconnect();
            cancelAnimationFrame(animation);
            image.onload = null;
        };
    }, [tile]);
    return <canvas ref={canvasRef} className="farm-floor" style={{height: tile.frameHeight || 1}} aria-hidden="true"/>;
}
