import seed from '../assets/grades/SEED.png';
import sprout from '../assets/grades/SPROUT.png';
import leaf from '../assets/grades/LEAF.png';
import flower from '../assets/grades/FLOWER.png';
import tree from '../assets/grades/TREE.png';
import forest from '../assets/grades/FOREST.png';
import field from '../assets/grades/FIELD.png';
import rainbow from '../assets/grades/RAINBOW.png';
import starlight from '../assets/grades/STARLIGHT.png';
import moonlight from '../assets/grades/MOONLIGHT.png';
import sunlight from '../assets/grades/SUNLIGHT.png';
import paradise from '../assets/grades/PARADISE.png';

// Bounds exclude the transparent margins of the supplied 1254px images.
export const icons: Record<string, { src: string; bounds: [number, number, number, number] }> = {
    SEED: {src: seed, bounds: [463, 481, 777, 818]},
    SPROUT: {src: sprout, bounds: [403, 471, 850, 843]},
    LEAF: {src: leaf, bounds: [371, 442, 865, 881]},
    FLOWER: {src: flower, bounds: [344, 314, 909, 1013]},
    TREE: {src: tree, bounds: [359, 339, 892, 939]},
    FOREST: {src: forest, bounds: [305, 327, 946, 984]},
    FIELD: {src: field, bounds: [332, 444, 902, 866]},
    RAINBOW: {src: rainbow, bounds: [323, 419, 929, 866]},
    STARLIGHT: {src: starlight, bounds: [356, 393, 886, 874]},
    MOONLIGHT: {src: moonlight, bounds: [335, 395, 871, 894]},
    SUNLIGHT: {src: sunlight, bounds: [235, 215, 1017, 1046]},
    PARADISE: {src: paradise, bounds: [135, 170, 1112, 1109]},
};

export default function FarmGradeIcon({grade}: { grade?: string | null }) {
    const icon = icons[grade || 'SEED'] || icons.SEED;
    const [left, top, right, bottom] = icon.bounds;
    const width = right - left + 1;
    const height = bottom - top + 1;
    const scale = 30 / Math.max(width, height);
    return <span className="account-grade-icon" aria-hidden="true">
    <img src={icon.src} alt="" style={{
        width: 1254 * scale,
        height: 1254 * scale,
        left: (32 - width * scale) / 2 - left * scale,
        top: (32 - height * scale) / 2 - top * scale,
    }}/>
  </span>;
}
