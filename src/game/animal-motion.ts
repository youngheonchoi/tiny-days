export type Direction = 'LEFT' | 'RIGHT';
export type Action = `WALK_${Direction}` | `EAT_${Direction}`;
export type Clip = { startFrame: number; frameCount: number; fps: number; loop: boolean };
export type Motion = {
    x: number;
    target: number;
    direction: Direction;
    action: Action;
    elapsed: number;
    speed: number
};
const clamp = (value: number, max: number) => Math.max(0, Math.min(max, value));

function destination(state: Motion, max: number, random: () => number) {
    const available = state.direction === 'RIGHT' ? max - state.x : state.x;
    const distance = Math.min(available, 32 + random() * 128);
    state.target = state.x + (state.direction === 'RIGHT' ? distance : -distance);
}

export function createMotion(x: number, max: number, random = Math.random): Motion {
    const direction = random() < 0.5 ? 'LEFT' : 'RIGHT';
    const state: Motion = {
        x: clamp(x, max),
        target: 0,
        direction,
        action: `WALK_${direction}`,
        elapsed: 0,
        speed: 11.2 + random() * 6.4
    };
    destination(state, max, random);
    return state;
}

export function eat(state: Motion) {
    if (state.action.startsWith('EAT')) return;
    state.action = `EAT_${state.direction}`;
    state.elapsed = 0;
}

export function approachFood(state: Motion, foodX: number, delta: number, max: number) {
    state.x = clamp(state.x, max);
    state.target = clamp(foodX, max);
    const distance = state.target - state.x;
    const direction = distance < 0 ? 'LEFT' : distance > 0 ? 'RIGHT' : state.direction;
    if (direction !== state.direction || state.action !== `WALK_${direction}`) state.elapsed = 0;
    state.direction = direction;
    state.action = `WALK_${direction}`;
    state.elapsed += delta;
    const step = state.speed * delta / 1000;
    state.x += Math.sign(distance) * Math.min(Math.abs(distance), step);
    return Math.abs(state.target - state.x) <= 1;
}

export function advance(state: Motion, delta: number, max: number, clips: Record<Action, Clip>, random = Math.random) {
    state.x = clamp(state.x, max);
    state.target = clamp(state.target, max);
    state.elapsed += delta;
    if (state.action.startsWith('EAT')) {
        const clip = clips[state.action];
        if (state.elapsed < clip.frameCount / clip.fps * 1000) return;
        state.action = `WALK_${state.direction}`;
        state.elapsed = 0;
        return;
    }
    const distance = state.target - state.x;
    const step = state.speed * delta / 1000;
    if (Math.abs(distance) > step) {
        state.x += Math.sign(distance) * step;
    } else {
        state.x = state.target;
        state.direction = state.direction === 'RIGHT' ? 'LEFT' : 'RIGHT';
        if (state.x <= 0) state.direction = 'RIGHT';
        if (state.x >= max) state.direction = 'LEFT';
        state.action = `WALK_${state.direction}`;
        state.elapsed = 0;
        destination(state, max, random);
    }
}

export function animationFrame(clip: Clip, elapsed: number) {
    const frame = Math.floor(elapsed * clip.fps / 1000);
    return clip.startFrame + (clip.loop ? frame % clip.frameCount : Math.min(frame, clip.frameCount - 1));
}
