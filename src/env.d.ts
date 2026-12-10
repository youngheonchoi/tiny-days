/// <reference types="vite/client" />
interface Window {
    desktop?: {
        getDashboardOpacity(): Promise<number | null>;
        setDashboardOpacity(value: number): void;
        authRequest(operation: string, payload?: Record<string, string>): Promise<{
            ok: boolean;
            data?: unknown;
            status?: number;
            message?: string
        }>;
        getFarmName(): Promise<string>;
        getFarmProfile(): Promise<import('./api/auth').Profile>;
        onProfileChanged(callback: (profile: import('./api/auth').Profile) => void): () => void;
        onAnimalsChanged(callback: () => void): () => void;
        quitApp(): Promise<void>;
        beginFarmAdjust(mode: 'move' | 'left' | 'right'): Promise<boolean>;
        endFarmAdjust(): Promise<boolean>;
        nudgeFarm(mode: 'move' | 'left' | 'right', delta: number): Promise<boolean>;
        openFarm(): Promise<void>;
        visitFarm(id: string): Promise<boolean>;
        getFarmVisit(): Promise<string | null>;
        returnHome(): Promise<void>;
        openFriends(): Promise<void>;
        onOpenFriends(callback: () => void): () => void;
        onFarmVisit(callback: (id: string | null) => void): () => void;
        hideFarm(): Promise<void>;
        startDecorationPlacement(id: string): Promise<boolean>;
        getPendingDecoration(): Promise<string | null>;
        finishDecorationPlacement(): Promise<void>;
        setFarmEditing(editing: boolean): void;
        onDecorationPlacement(callback: () => void): () => void;
        onDecorationsChanged(callback: () => void): () => void;
        onInventoryChanged(callback: () => void): () => void;
        onFloorChanged(callback: () => void): () => void;
        openDashboard(): Promise<void>;
        setClickThrough(ignore: boolean): void;
    };
}
