const {contextBridge, ipcRenderer} = require('electron');
contextBridge.exposeInMainWorld('desktop', {
    getDashboardOpacity: () => ipcRenderer.invoke('dashboard:opacity'),
    setDashboardOpacity: (value) => ipcRenderer.send('dashboard:set-opacity', value),
    authRequest: (operation, payload) => ipcRenderer.invoke('auth:request', operation, payload),
    onProfileChanged: (callback) => {
        const listener = (_event, profile) => callback(profile);
        ipcRenderer.on('auth:profile-changed', listener);
        return () => ipcRenderer.removeListener('auth:profile-changed', listener);
    },
    getFarmName: () => ipcRenderer.invoke('farm:name'),
    getFarmProfile: () => ipcRenderer.invoke('farm:profile'),
    onAnimalsChanged: (callback) => {
        const listener = () => callback();
        ipcRenderer.on('farm:animals-changed', listener);
        return () => ipcRenderer.removeListener('farm:animals-changed', listener);
    },
    quitApp: () => ipcRenderer.invoke('app:quit'),
    beginFarmAdjust: (mode) => ipcRenderer.invoke('farm:adjust-begin', mode),
    endFarmAdjust: () => ipcRenderer.invoke('farm:adjust-end'),
    nudgeFarm: (mode, delta) => ipcRenderer.invoke('farm:nudge', mode, delta),
    openFarm: () => ipcRenderer.invoke('farm:open'),
    visitFarm: (id) => ipcRenderer.invoke('farm:visit', id),
    getFarmVisit: () => ipcRenderer.invoke('farm:get-visit'),
    returnHome: () => ipcRenderer.invoke('farm:return-home'),
    openFriends: () => ipcRenderer.invoke('dashboard:friends'),
    onOpenFriends: (callback) => {
        const listener = () => callback();
        ipcRenderer.on('dashboard:friends', listener);
        ipcRenderer.invoke('dashboard:pending-friends').then(pending => {if (pending) callback();});
        return () => ipcRenderer.removeListener('dashboard:friends', listener);
    },
    onFarmVisit: (callback) => {
        const listener = (_event, id) => callback(id);
        ipcRenderer.on('farm:visit-changed', listener);
        return () => ipcRenderer.removeListener('farm:visit-changed', listener);
    },
    hideFarm: () => ipcRenderer.invoke('farm:hide'),
    startDecorationPlacement: (id) => ipcRenderer.invoke('farm:place-decoration', id),
    getPendingDecoration: () => ipcRenderer.invoke('farm:pending-decoration'),
    finishDecorationPlacement: () => ipcRenderer.invoke('farm:finish-decoration'),
    setFarmEditing: (editing) => ipcRenderer.send('farm:editing', Boolean(editing)),
    onDecorationPlacement: (callback) => {
        const listener = () => callback();
        ipcRenderer.on('farm:decoration-placement', listener);
        return () => ipcRenderer.removeListener('farm:decoration-placement', listener);
    },
    onDecorationsChanged: (callback) => {
        const listener = () => callback();
        ipcRenderer.on('farm:decorations-changed', listener);
        return () => ipcRenderer.removeListener('farm:decorations-changed', listener);
    },
    onInventoryChanged: (callback) => {
        const listener = () => callback();
        ipcRenderer.on('inventory:changed', listener);
        return () => ipcRenderer.removeListener('inventory:changed', listener);
    },
    onFloorChanged: (callback) => {
        const listener = () => callback();
        ipcRenderer.on('farm:floor-changed', listener);
        return () => ipcRenderer.removeListener('farm:floor-changed', listener);
    },
    openDashboard: () => ipcRenderer.invoke('dashboard:open'),
    setClickThrough: (ignore) => ipcRenderer.send('farm:click-through', Boolean(ignore)),
});
