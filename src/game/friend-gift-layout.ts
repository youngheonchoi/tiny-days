// Keep individual boxes clickable in a narrow farm, including when a basket occupies the floor.
export function friendGiftLayout<T extends {id: string; position: number}>(gifts: T[], width: number, basket: boolean, basketX = width / 2) {
    const boxWidth = 44, gap = 4;
    const min = boxWidth / 2, max = Math.max(min, width - boxWidth / 2);
    const occupied: {x: number; row: number}[] = basket ? [{x: basketX, row: 0}] : [];
    return gifts.map(gift => {
        const wanted = Math.max(min, Math.min(max, gift.position * width));
        const candidates = [wanted];
        for (let x = min; x <= max; x += boxWidth + gap) candidates.push(x);
        candidates.sort((a,b) => Math.abs(a-wanted) - Math.abs(b-wanted));
        let row = 0, x: number | undefined;
        while (x === undefined) {
            x = candidates.find(candidate => occupied.every(p => p.row !== row || Math.abs(p.x-candidate) >= boxWidth+gap));
            if (x === undefined) row++;
        }
        occupied.push({x,row});
        return {...gift,x,bottom:row*48};
    });
}
