// Focus and visibility events may describe the same return to a window.
export function createActivationRefresh(isActive: () => boolean, refresh: () => void) {
    let active = isActive();
    return () => {
        const next = isActive();
        const returned = next && !active;
        active = next;
        if (returned) refresh();
    };
}
