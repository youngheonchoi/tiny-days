import Phaser from 'phaser';
import { FarmSign } from './FarmSign';

const ANIMAL_SCALE = 0.5;
const FOOT_OFFSET = 1;
const EDGE_MARGIN = 32;

export class FarmScene extends Phaser.Scene {
  private clouds: Phaser.GameObjects.Graphics[] = [];
  private quokka!: Phaser.GameObjects.Container;
  private sign!: FarmSign;
  private grass!: Phaser.GameObjects.Graphics;
  private bubble!: Phaser.GameObjects.Text;
  private direction = 1;
  private fedUntil = 0;
  private hovering = false;
  private clicks = 0;
  constructor() { super('FarmScene'); }
  create() {
    this.clouds = [0, 1].map((index) => {
      const cloud = this.add.graphics().setName('farm-cloud-' + index);
      cloud.fillStyle(0xe3e9e5).fillEllipse(0, 2, 32, 10);
      cloud.fillStyle(0xfffdf4).fillCircle(-8, 0, 6).fillCircle(0, -4, 8).fillCircle(9, 0, 6).fillEllipse(0, 2, 29, 8);
      cloud.setPosition(this.scale.width * (0.32 + index * 0.42), 62 + index * 12);
      cloud.setScale(index === 0 ? 1 : 0.75).setAlpha(0.85);
      return cloud;
    });
    this.grass = this.add.graphics();
    this.sign = new FarmSign(this, '작은 농장');
    window.desktop?.getFarmName().then(name => { if (name && this.sys.isActive()) this.sign.setFarmName(name); }).catch(() => {});
    const body = this.add.graphics();
    // Side-view quokka placeholder, drawn in code to stay crisp at desktop scale.
    body.lineStyle(6, 0x816044).beginPath().moveTo(-23, -15).lineTo(-44, -5).lineTo(-49, -9).strokePath();
    body.fillStyle(0x9d7953).fillEllipse(-9, -25, 53, 45);
    body.fillStyle(0xc5a477).fillEllipse(0, -22, 30, 32);
    body.fillStyle(0x74563f).fillEllipse(-17, -4, 24, 9).fillEllipse(15, -4, 23, 8);
    body.fillStyle(0x8e694b).fillCircle(7, -57, 9);
    body.fillStyle(0xc79f79).fillCircle(7, -57, 5);
    body.fillStyle(0xaf895e).fillEllipse(18, -39, 47, 43);
    body.fillStyle(0x8e694b).fillCircle(27, -59, 9);
    body.fillStyle(0xcfac87).fillCircle(27, -59, 5);
    body.fillStyle(0xddc29c).fillEllipse(30, -32, 28, 22);
    body.fillStyle(0x302a25).fillCircle(27, -44, 3.2);
    body.fillStyle(0xfff8e9).fillCircle(28, -45, 1);
    body.fillStyle(0x47362a).fillEllipse(40, -36, 9, 6);
    body.lineStyle(2, 0x654733).beginPath().moveTo(39, -32).lineTo(34, -27).lineTo(28, -28).strokePath();
    body.fillStyle(0xc59a78).fillEllipse(23, -34, 8, 5);
    body.fillStyle(0x94704e).fillEllipse(17, -19, 12, 22);
    const hitArea = this.add.zone(0, -36, 106, 90).setInteractive({ useHandCursor: true });
    this.quokka = this.add.container(180, 0, [body, hitArea]).setScale(ANIMAL_SCALE);
    this.bubble = this.add.text(0, 0, '클릭해서 먹이 주기', { fontFamily: 'Malgun Gothic, sans-serif', fontSize: '11px', color: '#34442e', backgroundColor: '#fffbea', padding: { x: 7, y: 4 } }).setOrigin(0.5, 1).setVisible(false);
    hitArea.on('pointerdown', () => { this.clicks++; this.fedUntil = this.time.now + 1800; this.bubble.setText(`냠냠! (${this.clicks})`); });
    this.input.on('pointermove', (pointer: Phaser.Input.Pointer) => {
      const bounds = new Phaser.Geom.Rectangle(this.quokka.x - 53 * ANIMAL_SCALE, this.quokka.y - 81 * ANIMAL_SCALE, 106 * ANIMAL_SCALE, 90 * ANIMAL_SCALE);
      const interactive = bounds.contains(pointer.x, pointer.y);
      this.hovering = interactive;
      // Only animals and visible controls capture clicks; empty space stays transparent to input.
      const overControl = Array.from(document.querySelectorAll('[data-farm-control]')).some((element) => {
        const bounds = element.getBoundingClientRect();
        return pointer.x >= bounds.left && pointer.x <= bounds.right && pointer.y >= bounds.top && pointer.y <= bounds.bottom;
      });
      const adjusting = document.querySelector('.farm-shell')?.getAttribute('data-adjusting') === 'true';
      window.desktop?.setClickThrough(!interactive && !overControl && !adjusting);
    });
    const leave = () => { this.hovering = false; window.desktop?.setClickThrough(true); };
    this.game.canvas.addEventListener('mouseleave', leave);
    this.events.once(Phaser.Scenes.Events.SHUTDOWN, () => this.game.canvas.removeEventListener('mouseleave', leave));
    this.scale.on('resize', this.layout, this);
    this.events.once(Phaser.Scenes.Events.SHUTDOWN, () => this.scale.off('resize', this.layout, this));
    this.layout();
  }
  private layout() {
    const { width, height } = this.scale;
    this.sign.layout(height);
    for (const cloud of this.clouds) {
      if (cloud.x > width + 20) cloud.x = -20;
    }
    // Leave the base transparent so the taskbar itself becomes the floor.
    this.grass.clear();
    for (let x = 20, tuft = 0; x < width - 16; x += 38 + (tuft % 3) * 9, tuft++) {
      const tip = height - 4 - (tuft % 3);
      this.grass.fillStyle(tuft % 2 ? 0x7f9e61 : 0x6e8e52);
      this.grass.fillTriangle(x - 4, height, x - 6, tip + 1, x, height);
      this.grass.fillTriangle(x - 1, height, x + 1, tip - 2, x + 3, height);
      this.grass.fillStyle(0x9ab67a);
      this.grass.fillTriangle(x + 1, height, x + 6, tip, x + 4, height);
    }
    this.quokka.y = height - FOOT_OFFSET;
    this.quokka.x = Phaser.Math.Clamp(this.quokka.x, EDGE_MARGIN, Math.max(EDGE_MARGIN, width - EDGE_MARGIN));
  }
  update(time: number, delta: number) {
    if (!this.quokka) return;
    this.clouds.forEach((cloud, index) => {
      // Decorative only: clouds drift through without capturing desktop clicks.
      cloud.x += Math.min(delta, 50) * (0.006 + index * 0.002);
      if (cloud.x > this.scale.width + 20) cloud.x = -20;
    });
    if (!this.hovering && time > this.fedUntil) {
      this.quokka.x += this.direction * Math.min(delta, 50) * 0.018;
      if (this.quokka.x > this.scale.width - EDGE_MARGIN) this.direction = -1;
      if (this.quokka.x < EDGE_MARGIN) this.direction = 1;
      this.quokka.scaleX = this.direction * ANIMAL_SCALE;
      this.quokka.y = this.scale.height - FOOT_OFFSET + Math.sin(time / 150) * 0.6;
    }
    this.bubble.setVisible(this.hovering || time <= this.fedUntil);
    if (time > this.fedUntil) this.bubble.setText('먹이 주기');
    this.bubble.setPosition(Phaser.Math.Clamp(this.quokka.x, 60, Math.max(60, this.scale.width - 60)), this.quokka.y - 40);
  }
}
