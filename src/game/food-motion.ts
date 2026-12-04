export type FoodDrop = {
    id: string;
    position: number;
    startY: number;
    createdAt: number;
    landedAt: number;
    expiresAt: number
};

export function createFoodDrop(id: string, position: number, startY: number, now: number): FoodDrop {
    return {id, position, startY, createdAt: now, landedAt: now + 600, expiresAt: now + 30_000};
}

export function activeFoodDrops(drops: FoodDrop[], now: number) {
    return drops.filter(drop => now < drop.expiresAt);
}

export type FoodCandidate = { id: string; x: number; landed: boolean };
export type HungryAnimal = { id: string; x: number; fullness: number };

// Keep a pursuit stable until its food/animal is no longer eligible, then assign
// the remaining nearest pairs. A drop and an animal each participate only once.
export function assignFood(animals: HungryAnimal[], food: FoodCandidate[], previous: Record<string, string> = {}) {
    const eligible = animals.filter(a => a.fullness < 100);
    const landed = food.filter(f => f.landed);
    const assignments: Record<string, string> = {};
    const used = new Set<string>();
    for (const animal of eligible) {
        const id = previous[animal.id];
        if (id && !used.has(id) && landed.some(f => f.id === id)) {
            assignments[animal.id] = id;
            used.add(id);
        }
    }
    const pairs = eligible.flatMap(a => landed.map(f => ({animal: a.id, food: f.id, distance: Math.abs(a.x - f.x)})))
            .sort((a, b) => a.distance - b.distance || a.animal.localeCompare(b.animal) || a.food.localeCompare(b.food));
    for (const pair of pairs) if (!assignments[pair.animal] && !used.has(pair.food)) {
        assignments[pair.animal] = pair.food;
        used.add(pair.food);
    }
    return assignments;
}
