import Phaser from 'phaser';

/** A separate scene object anchored to the farm's left edge. */
export class FarmSign extends Phaser.GameObjects.Container {
  private label: Phaser.GameObjects.Text;

  constructor(scene: Phaser.Scene, farmName: string) {
    super(scene, 0, 0);
    this.setName('farm-sign');
    const wood = scene.add.graphics();
    // Upright and overhanging beam form a small wooden street sign.
    wood.fillStyle(0x60452f).fillRoundedRect(0, -68, 7, 68, 2);
    wood.fillStyle(0x98734b).fillRoundedRect(1, -68, 79, 6, 2);
    wood.fillStyle(0xb18a59).fillRect(1, -67, 77, 2).fillRect(1, -60, 2, 58);
    wood.lineStyle(2, 0x73563b).lineBetween(5, -50, 21, -63);
    // Two short straps suspend the name board below the beam.
    wood.lineStyle(1, 0x635444).lineBetween(24, -62, 24, -55).lineBetween(68, -62, 68, -55);
    wood.fillStyle(0x755035).fillRoundedRect(11, -56, 70, 23, 3);
    wood.fillStyle(0xc59b66).fillRoundedRect(12, -55, 68, 21, 2);
    wood.lineStyle(1, 0xd7b780).lineBetween(16, -53, 75, -53);
    wood.lineStyle(1, 0xa87d4e).lineBetween(17, -37, 44, -37).lineBetween(60, -36, 75, -36);
    wood.fillStyle(0x79563c).fillCircle(16, -45, 1).fillCircle(76, -45, 1);
    this.label = scene.add.text(46, -44, '', {
      fontFamily: 'Malgun Gothic, sans-serif', fontSize: '10px',
      fontStyle: 'bold', color: '#483523',
    }).setOrigin(0.5);
    this.add([wood, this.label]);
    this.setFarmName(farmName);
    scene.add.existing(this);
  }

  setFarmName(farmName: string) {
    this.label.setText(farmName);
    this.label.setScale(Math.min(1, 55 / Math.max(1, this.label.width)));
    return this;
  }

  layout(height: number) {
    // Local coordinates keep the sign attached even when the window's left edge moves.
    this.setPosition(18, height - 1);
  }
}
