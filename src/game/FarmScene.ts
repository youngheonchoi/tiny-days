import Phaser from 'phaser';
import {FarmSign} from './FarmSign';
import type {Profile} from '../api/auth';

export class FarmScene extends Phaser.Scene {
    private clouds: Phaser.GameObjects.Graphics[] = [];
    private sign!: FarmSign;
    private pointer: { x: number; y: number } | null = null;
    private clickThrough: boolean | null = null;

    constructor(private readonly visitProfile?: Profile) {
        super('FarmScene');
    }

    create() {
        const cloudPositions = [0.05, 0.17, 0.36, 0.44, 0.72, 0.93];
        this.clouds = cloudPositions.map((position, index) => {
            const cloud = this.add.graphics().setName('farm-cloud-' + index);
            cloud.fillStyle(0xe3e9e5).fillEllipse(0, 2, 32, 10);
            cloud.fillStyle(0xfffdf4).fillCircle(-8, 0, 6).fillCircle(0, -4, 8).fillCircle(9, 0, 6).fillEllipse(0, 2, 29, 8);
            cloud.setPosition(this.scale.width * position, 62 + (index % 2) * 12);
            cloud.setScale(index % 2 === 0 ? 1 : 0.75).setAlpha(0.85);
            return cloud;
        });
        this.sign = new FarmSign(this, '작은 농장');
        const displayProfile = (profile: Profile) => {
            if (!this.sys.isActive() || !profile?.authenticated) return;
            if (profile.farmName) this.sign.setFarmName(profile.farmName);
            this.sign.setGrade(profile.farmGrade);
        };
        const unsubscribeProfile = this.visitProfile ? undefined : window.desktop?.onProfileChanged(displayProfile);
        if (this.visitProfile) {
            // A scene is still CREATING here; isActive() becomes true after create returns.
            this.sign.setFarmName(this.visitProfile.farmName || '친구 농장');
            this.sign.setGrade(this.visitProfile.farmGrade);
        }
        else window.desktop?.getFarmProfile().then(displayProfile).catch(() => {});
        this.events.once(Phaser.Scenes.Events.SHUTDOWN, () => unsubscribeProfile?.());
        const move = (event: MouseEvent) => {
            this.pointer = {x: event.clientX, y: event.clientY};
            this.updateClickThrough();
        };
        const leave = (event: MouseEvent) => {
            if (!event.relatedTarget) {
                this.pointer = null;
                this.updateClickThrough();
            }
        };
        window.addEventListener('mousemove', move);
        window.addEventListener('mouseout', leave);
        this.events.once(Phaser.Scenes.Events.SHUTDOWN, () => {
            window.removeEventListener('mousemove', move);
            window.removeEventListener('mouseout', leave);
        });
        this.scale.on('resize', this.layout, this);
        this.events.once(Phaser.Scenes.Events.SHUTDOWN, () => this.scale.off('resize', this.layout, this));
        this.layout();
    }

    private layout() {
        this.sign.layout(this.scale.height);
        for (const cloud of this.clouds) {
            if (cloud.x > this.scale.width + 20) cloud.x = -20;
        }
    }

    update(_time: number, delta: number) {
        // Animals move beneath a stationary cursor too, so refresh their native hit regions each frame.
        this.updateClickThrough();
        this.clouds.forEach((cloud, index) => {
            cloud.x += Math.min(delta, 50) * (0.006 + index * 0.002);
            if (cloud.x > this.scale.width + 20) cloud.x = -20;
        });
    }

    private updateClickThrough() {
        const pointer = this.pointer;
        const overControl = pointer && Array.from(document.querySelectorAll('[data-farm-control]')).some(element => {
            const bounds = element.getBoundingClientRect();
            return pointer.x >= bounds.left && pointer.x <= bounds.right && pointer.y >= bounds.top && pointer.y <= bounds.bottom;
        });
        const shell = document.querySelector('.farm-shell');
        const ignore = !overControl && shell?.getAttribute('data-adjusting') !== 'true' && shell?.getAttribute('data-decorating') !== 'true';
        const next = ignore;
        if (next !== this.clickThrough) {
            this.clickThrough = next;
            window.desktop?.setClickThrough(next);
        }
    }
}
