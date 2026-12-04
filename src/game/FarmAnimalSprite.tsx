import {useEffect, useRef} from 'react';
import type {FloorTile} from './FarmFloor';
import {advance, animationFrame, approachFood, createMotion, eat} from './animal-motion';
import type {Action, Clip, Motion} from './animal-motion';
import {bottomPadding, clipBottomPadding} from './sprite-ground';
import {bubbles} from '../api/care';
import type {CareAnimal} from '../api/care';
import type {FoodTarget} from './FarmFeeding';

export type AnimalSprite = FloorTile & { animations?: Partial<Record<Action, Clip>> };
const actions: Action[] = ['WALK_LEFT', 'WALK_RIGHT', 'EAT_LEFT', 'EAT_RIGHT'];

export default function FarmAnimalSprite({
                                             name,
                                             sprite,
                                             width,
                                             height,
                                             areaWidth,
                                             initialPosition,
                                             bubble,
                                             onPet,
                                             feedVersion = 0,
                                             foodTarget,
                                             onFoodReached,
                                             onPosition
                                         }: {
    name: string; sprite: AnimalSprite; width: number; height: number; areaWidth: number; initialPosition: number;
    bubble: CareAnimal['bubble']; onPet: () => void; feedVersion?: number;
    foodTarget?: FoodTarget; onFoodReached: (id: string) => void; onPosition: (x: number) => void;
}) {
    const button = useRef<HTMLButtonElement>(null);
    const canvas = useRef<HTMLCanvasElement>(null);
    const motion = useRef<Motion | null>(null);
    const bounds = useRef({max: 0, initialPosition});
    const feeding = useRef({foodTarget, onFoodReached, onPosition, width, areaWidth});
    feeding.current = {foodTarget, onFoodReached, onPosition, width, areaWidth};
    bounds.current = {max: Math.max(0, areaWidth - width), initialPosition};
    const animated = actions.every(action => {
        const clip = sprite.animations?.[action];
        return clip && clip.frameCount > 0 && clip.fps > 0;
    });
    useEffect(() => {
        if (feedVersion && animated && motion.current) eat(motion.current);
    }, [feedVersion, animated]);

    useEffect(() => {
        const element = canvas.current, control = button.current;
        const context = element?.getContext('2d');
        if (!element || !control || !context || !sprite.imageDataUrl || !sprite.frameWidth || !sprite.frameHeight) return;
        const frameWidth = sprite.frameWidth, frameHeight = sprite.frameHeight;
        element.width = frameWidth;
        element.height = frameHeight;
        context.imageSmoothingEnabled = false;
        const image = new Image();
        let disposed = false, animation = 0, lastTime = 0, elapsed = 0, lastFrame = -1, nextClaimAt = 0;
        const clips = sprite.animations as Record<Action, Clip>;
        const groundOffsets = new Map<string, number>();

        function draw(time: number) {
            if (disposed) return;
            const delta = lastTime ? Math.min(50, Math.max(0, time - lastTime)) : 0;
            lastTime = time;
            const {max, initialPosition: initial} = bounds.current;
            if (!motion.current) motion.current = createMotion(initial * max, max);
            const state = motion.current;
            const food = feeding.current.foodTarget;
            if (food && !state.action.startsWith('EAT')) {
                const reached = approachFood(state, food.position * feeding.current.areaWidth - feeding.current.width / 2, delta, max);
                if (reached && time >= nextClaimAt) {
                    nextClaimAt = time + 1500;
                    feeding.current.onFoodReached(food.id);
                }
            } else if (animated) advance(state, delta, max, clips);
            else state.x = Math.min(max, state.x);
            control!.style.transform = `translateX(${state.x}px)`;
            feeding.current.onPosition(state.x + feeding.current.width / 2);
            elapsed += delta;
            const frame = animated ? animationFrame(clips[state.action], state.elapsed)
                    : (sprite.startFrame || 0) + Math.floor(elapsed * (sprite.fps || 1) / 1000) % (sprite.frameCount || 1);
            if (frame !== lastFrame) {
                const columns = Math.floor(image.naturalWidth / frameWidth);
                context!.clearRect(0, 0, frameWidth, frameHeight);
                context!.drawImage(image, frame % columns * frameWidth, Math.floor(frame / columns) * frameHeight,
                        frameWidth, frameHeight, 0, groundOffsets.get(animated ? state.action : 'preview') || 0, frameWidth, frameHeight);
                lastFrame = frame;
            }
            animation = requestAnimationFrame(draw);
        }

        image.onload = () => {
            if (disposed) return;
            const probe = document.createElement('canvas');
            probe.width = frameWidth;
            probe.height = frameHeight;
            const probeContext = probe.getContext('2d', {willReadFrequently: true});
            if (probeContext) {
                const columns = Math.floor(image.naturalWidth / frameWidth);
                const offsets = new Map<number, number>();
                const sequences = animated ? actions.map(action => ({key: action, ...clips[action]}))
                        : [{key: 'preview', startFrame: sprite.startFrame || 0, frameCount: sprite.frameCount || 1}];
                for (const sequence of sequences) {
                    const paddings: number[] = [];
                    for (let index = 0; index < sequence.frameCount; index++) {
                        const frame = sequence.startFrame + index;
                        let padding = offsets.get(frame);
                        if (padding === undefined) {
                            probeContext.clearRect(0, 0, frameWidth, frameHeight);
                            probeContext.drawImage(image, frame % columns * frameWidth, Math.floor(frame / columns) * frameHeight,
                                    frameWidth, frameHeight, 0, 0, frameWidth, frameHeight);
                            padding = bottomPadding(probeContext.getImageData(0, 0, frameWidth, frameHeight).data, frameWidth, frameHeight);
                            offsets.set(frame, padding);
                        }
                        paddings.push(padding);
                    }
                    groundOffsets.set(sequence.key, clipBottomPadding(paddings, frameHeight));
                }
            }
            animation = requestAnimationFrame(draw);
        };
        image.src = sprite.imageDataUrl;
        return () => {
            disposed = true;
            image.onload = null;
            cancelAnimationFrame(animation);
        };
    }, [sprite, animated]);

    return <button ref={button} type="button" className="farm-animal" data-farm-control
                   aria-label={`${name} 쓰다듬기${bubble ? ' · ' + bubbles[bubble].label : ''}`}
                   title={`${name} · 클릭해서 쓰다듬기`}
                   style={{width, height}}
                   onPointerEnter={() => window.desktop?.setClickThrough(false)}
                   onFocus={() => window.desktop?.setClickThrough(false)}
                   onClick={() => {
                       if (animated && motion.current) eat(motion.current);
                       onPet();
                   }}>
        {bubble && <svg className={'animal-bubble need-' + bubble} viewBox={bubbles[bubble].viewBox}
                        role="img" aria-label={bubbles[bubble].label} focusable="false">
            <image href={bubbles[bubble].image} width={bubbles[bubble].width} height={bubbles[bubble].height}/>
        </svg>}
        <canvas ref={canvas} style={{width: '100%', height: '100%', display: 'block', imageRendering: 'pixelated'}}/>
    </button>;
}
