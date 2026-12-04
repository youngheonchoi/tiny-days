import Phaser from 'phaser';
import {icons} from '../ui/FarmGradeIcon';

/** A separate scene object anchored to the farm's left edge. */
export class FarmSign extends Phaser.GameObjects.Container {
    private label: Phaser.GameObjects.Text;
    private badge?: Phaser.GameObjects.Image;
    private grade = '';

    constructor(scene: Phaser.Scene, farmName: string) {
        super(scene, 0, 0);
        this.setName('farm-sign');
        const wood = scene.add.graphics();
        // Upright and overhanging beam form a small wooden street sign.
        wood.fillStyle(0x60452f).fillRoundedRect(0, -68, 7, 68, 2);
        wood.fillStyle(0x98734b).fillRoundedRect(1, -68, 109, 6, 2);
        wood.fillStyle(0xb18a59).fillRect(1, -67, 107, 2).fillRect(1, -60, 2, 58);
        wood.lineStyle(2, 0x73563b).lineBetween(5, -50, 21, -63);
        // Two short straps suspend the name board below the beam.
        wood.lineStyle(1, 0x635444).lineBetween(24, -62, 24, -55).lineBetween(98, -62, 98, -55);
        wood.fillStyle(0x755035).fillRoundedRect(11, -56, 100, 23, 3);
        wood.fillStyle(0xc59b66).fillRoundedRect(12, -55, 98, 21, 2);
        wood.lineStyle(1, 0xd7b780).lineBetween(16, -53, 105, -53);
        wood.lineStyle(1, 0xa87d4e).lineBetween(17, -37, 44, -37).lineBetween(90, -36, 105, -36);
        wood.fillStyle(0x79563c).fillCircle(16, -45, 1).fillCircle(106, -45, 1);
        this.label = scene.add.text(70, -44, '', {
            fontFamily: 'Malgun Gothic, sans-serif', fontSize: '10px',
            fontStyle: 'bold', color: '#483523',
        }).setOrigin(0.5);
        this.add([wood, this.label]);
        this.setFarmName(farmName);
        scene.add.existing(this);
    }

    setFarmName(farmName: string) {
        this.label.setText(farmName);
        this.label.setScale(Math.min(1, 56 / Math.max(1, this.label.width)));
        return this;
    }

    setGrade(grade: string | null | undefined) {
        const code = grade && icons[grade] ? grade : 'SEED';
        if (this.grade === code) return;
        this.grade = code;
        this.badge?.setVisible(false);
        const key = 'farm-grade-' + code;
        const show = () => {
            if (!this.scene || this.grade !== code) return;
            if (!this.badge) {
                this.badge = this.scene.add.image(28, -44, key);
                this.add(this.badge);
            }
            this.badge.setTexture(key).setVisible(true);
            const scale = 16 / Math.max(this.badge.width, this.badge.height);
            this.badge.setScale(scale);
        };
        if (this.scene.textures.exists(key)) {
            show();
            return;
        }
        const image = new Image();
        image.onload = () => {
            if (!this.scene || this.grade !== code) return;
            const [left, top, right, bottom] = icons[code].bounds;
            const canvas = document.createElement('canvas');
            canvas.width = right - left + 1;
            canvas.height = bottom - top + 1;
            canvas.getContext('2d')?.drawImage(image, left, top, canvas.width, canvas.height, 0, 0, canvas.width, canvas.height);
            if (!this.scene.textures.exists(key)) this.scene.textures.addCanvas(key, canvas);
            show();
        };
        image.src = icons[code].src;
    }

    layout(height: number) {
        // Local coordinates keep the sign attached even when the window's left edge moves.
        this.setPosition(18, height - 1);
    }
}
