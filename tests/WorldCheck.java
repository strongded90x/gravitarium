package studio.gravitarium.lab;

import java.util.Arrays;

public final class WorldCheck {
    public static void main(String[] args) {
        ParticleWorld world = new ParticleWorld(32, 32, 4);
        world.flow = false;
        world.wall(3, 15, 28, 15, 0, false);
        world.wall(3, 9, 3, 15, 0, false);
        world.wall(28, 9, 28, 15, 0, false);
        world.matter[32 * 7 + 14] = ParticleWorld.SAND;
        for (int i = 0; i < 30; i++) world.step();
        int grams = 0;
        for (int x = 0; x < 32; x++) if (world.matter[32 * 14 + x] == ParticleWorld.SAND) grams++;
        assert grams == 1;
        world.wall(3, 15, 28, 15, 1, true);
        for (int i = 0; i < 30; i++) world.step();
        for (byte cell : world.matter) assert cell == 0;

        world.clear();
        world.gravity(1, 0);
        world.matter[32 * 7 + 14] = ParticleWorld.WATER;
        world.step();
        assert world.matter[32 * 7 + 16] == ParticleWorld.WATER;
        world.matter[32 * 18 + 14] = ParticleWorld.EMBER;
        world.life[32 * 18 + 14] = 10;
        world.step();
        assert world.matter[32 * 18 + 13] == ParticleWorld.EMBER;

        int[] scene = new int[32 * 32];
        Arrays.fill(scene, 0xffa0a0a0);
        world.camera.capture(scene);
        Arrays.fill(scene, 0xffb0b0b0);
        world.camera.update(scene);
        for (boolean cell : world.camera.solid) assert !cell;
        for (int y = 9; y < 21; y++) Arrays.fill(scene, y * 32 + 7, y * 32 + 23, 0xff473926);
        world.camera.update(scene);
        assert world.camera.solid[32 * 14 + 14];
        world.clear();
        world.gravity(0, 1);
        world.matter[32 * 7 + 14] = ParticleWorld.SAND;
        world.step();
        world.step();
        assert world.matter[32 * 8 + 14] == ParticleWorld.SAND;
        Arrays.fill(scene, 0xffb0b0b0);
        for (int i = 0; i < 4; i++) world.camera.update(scene);
        for (boolean cell : world.camera.solid) assert !cell;

        ParticleWorld emission = new ParticleWorld(80, 80, 3);
        emission.moveEmitter(.72f, .66f);
        emission.use(ParticleWorld.EMBER);
        emission.step();
        int particles = 0;
        for (int cell = 0; cell < emission.matter.length; cell++) {
            if (emission.matter[cell] != ParticleWorld.EMBER) continue;
            assert Math.abs(cell % 80 - 57) <= 8;
            assert Math.abs(cell / 80 - 52) <= 3;
            particles++;
        }
        assert particles > 0;
        System.out.println("Gravity, material flow, walls, silhouette and movable source checks passed.");
    }
}
