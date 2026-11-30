/// <reference types="vite/client" />
interface Window {
  desktop?: {
    authRequest(operation: string, payload?: Record<string, string>): Promise<{ ok: boolean; data?: unknown; status?: number; message?: string }>;
    getFarmName(): Promise<string>;
    quitApp(): Promise<void>;
    beginFarmAdjust(mode: 'move' | 'left' | 'right'): Promise<boolean>;
    endFarmAdjust(): Promise<boolean>;
    nudgeFarm(mode: 'move' | 'left' | 'right', delta: number): Promise<boolean>;
    openFarm(): Promise<void>;
    hideFarm(): Promise<void>;
    openDashboard(): Promise<void>;
    setClickThrough(ignore: boolean): void;
  };
}
