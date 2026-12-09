// Display estimates only. Actions and rewards are always validated by the server.
export type TimedAnimal = {
    fullness: number; health: number; intimacy: number;
    bubble: 'HEALTH' | 'HUNGER' | 'PET' | 'GROW' | null;
    nextPetAt: string | null; nextCheckAt: string; canGrow: boolean;
    serverTime?: string;
    walkEndsAt?: string | null;
};
const HOUR = 3600000, DAY = 24 * HOUR;

export function animalAt<T extends TimedAnimal>(animal: T, now: number): T {
    if (animal.walkEndsAt) return {...animal, bubble: null, canGrow: false};
    const measured = Date.parse(animal.serverTime ?? '');
    let nextHour = Date.parse(animal.nextCheckAt);
    if (!Number.isFinite(measured) || !Number.isFinite(nextHour) || now < measured) return animal;
    let {fullness, health, intimacy} = animal;
    const hungerAt = (at: number) => {
        if (at < nextHour) return;
        const hours = Math.floor((at - nextHour) / HOUR) + 1;
        fullness = Math.max(0, fullness - Math.min(hours, 20) * 5);
        nextHour += hours * HOUR;
    };
    // Midnight UTC is 09:00 Korea time, matching FarmAnimal.advance().
    for (let daily = Math.floor(measured / DAY) * DAY + DAY; daily <= now; daily += DAY) {
        hungerAt(daily);
        if (health === 0) intimacy = Math.max(0, intimacy - 3);
        else if (fullness === 0) health = Math.max(0, health - 20);
        if (health === 0 && intimacy === 0) break;
    }
    hungerAt(now);
    const canGrow = animal.canGrow && fullness === 100 && health === 100 && intimacy === 100;
    const petReady = animal.nextPetAt === null || now >= Date.parse(animal.nextPetAt);
    const bubble = health < 100 ? 'HEALTH' : fullness < 100 ? 'HUNGER' : petReady ? 'PET' : canGrow ? 'GROW' : null;
    return {...animal, fullness, health, intimacy, canGrow, bubble};
}
