package org.cheesefries.weather;

import java.util.List;

/** Small telescope charts. The real patterns are stylized, with fictional positions and scale. */
final class Constellations {
    private Constellations() {}

    record Figure(String id, String name, boolean real, float yaw, float altitude, float[][] points, int[][] edges) {}

    // Draw the charts upright at midnight. At that time the celestial half-turn around Z
    // puts local -Y overhead and reverses both tangent directions on the viewer's sky.
    private static float[] star(double right, double up, double brightness) {
        return new float[]{(float) -right, (float) -up, (float) brightness};
    }

    private static Figure chart(String id, String name, boolean real, int yaw, int altitude,
                                float[][] points, int[][] edges) {
        return new Figure(id, name, real, (float) Math.toRadians(yaw), (float) Math.toRadians(altitude), points, edges);
    }

    static final List<Figure> ALL = List.of(
        // Betelgeuse and Rigel at opposite corners, three closely spaced belt stars and a short sword.
        chart("orion", "Orion", true, 23, -42, new float[][]{
            star(-1.45, 2.1, .98), star(1.12, 1.85, .85), star(-.65, -.18, .88),
            star(0, 0, .93), star(.65, .18, .87), star(-1.07, -2.18, .79),
            star(1.46, -1.92, 1), star(.11, -.93, .68)
        }, new int[][]{{0,1},{0,2},{1,4},{2,3},{3,4},{2,5},{4,6},{5,6},{3,7}}),

        chart("big_dipper", "Big Dipper", true, 53, -23, new float[][]{
            star(-2.8, .58, .91), star(-1.85, 1.04, .86), star(-.95, .84, .9),
            star(.03, .24, .77), star(.57, -1.04, .93), star(2.23, -.91, .85), star(2.76, .49, 1)
        }, new int[][]{{0,1},{1,2},{2,3},{3,4},{4,5},{5,6},{6,3}}),

        chart("cassiopeia", "Cassiopeia", true, 87, -51, new float[][]{
            star(-2.56, 1.32, .78), star(-1.37, -.95, .87), star(-.12, .54, .99),
            star(1.15, -1.16, .96), star(2.69, .41, .89)
        }, new int[][]{{0,1},{1,2},{2,3},{3,4}}),

        chart("lyra", "Lyra", true, 140, -31, new float[][]{
            star(-1.22, 2.34, 1), star(.34, 1.1, .73), star(1.79, .56, .78),
            star(.71, -2.3, .9), star(-.79, -1.74, .83)
        }, new int[][]{{0,1},{1,2},{2,3},{3,4},{4,1}}),

        // Deneb to Albireo, with both wings meeting at Sadr.
        chart("northern_cross", "Northern Cross", true, 149, -62, new float[][]{
            star(.65, 2.58, 1), star(.21, .96, .91), star(-.25, -.72, .72),
            star(-.86, -2.68, .84), star(-1.96, 1.26, .82), star(2.25, .12, .86)
        }, new int[][]{{0,1},{1,2},{2,3},{4,1},{1,5}}),

        chart("leo_sickle", "The Sickle of Leo", true, 201, -21, new float[][]{
            star(1.51, 1.82, .77), star(.53, 2.47, .8), star(-1.04, 1.95, .87),
            star(-1.46, .5, .92), star(-.18, -.69, .79), star(.15, -2.57, 1)
        }, new int[][]{{0,1},{1,2},{2,3},{3,4},{4,5}}),

        chart("salmon", "The Leaping Salmon", false, 220, -41, new float[][]{
            star(-2.57, .4, .83), star(-2.22, -1.55, .75), star(-1.35, -.44, .97),
            star(-.38, .82, .81), star(1.27, 1.25, .89), star(2.66, .76, 1),
            star(1.55, -.28, .86), star(.05, -.81, .77)
        }, new int[][]{{0,1},{1,2},{2,0},{2,3},{3,4},{4,5},{5,6},{6,7},{7,2}}),

        chart("pickaxe", "The Pickaxe", false, 270, -29, new float[][]{
            star(-1.91, -2.02, .99), star(-.53, -.56, .76), star(.91, .98, 1),
            star(-.44, 1.93, .89), star(-1.99, 2.04, .84), star(1.87, -.34, .84), star(2.01, -1.89, .93)
        }, new int[][]{{0,1},{1,2},{4,3},{3,2},{2,5},{5,6}}),

        chart("lantern", "The Lantern", false, 278, -58, new float[][]{
            star(0, 2.68, .9), star(-.58, 1.59, .72), star(.58, 1.59, .72),
            star(-1.56, .84, .91), star(1.56, .84, .86), star(1.03, -1.91, .84),
            star(-1.03, -1.91, .8), star(0, -.24, 1), star(0, -1.91, .74)
        }, new int[][]{{0,1},{0,2},{1,2},{1,3},{2,4},{3,4},{4,5},{5,8},{8,6},{6,3},{8,7}}),

        chart("sailboat", "The Sailboat", false, 310, -33, new float[][]{
            star(-2.53, -.89, .82), star(-1.48, -1.96, .9), star(1.25, -1.96, .8),
            star(2.6, -.89, .94), star(-.47, -.89, .87), star(-.47, 2.42, 1),
            star(1.82, -.12, .82), star(-.47, -.12, .74)
        }, new int[][]{{0,1},{1,2},{2,3},{3,4},{4,0},{4,7},{7,5},{5,6},{6,7}}),

        chart("turtle", "The Sea Turtle", false, 337, -55, new float[][]{
            star(0, 2.55, 1), star(0, 1.57, .82), star(-1.12, .51, .9),
            star(-.92, -1.07, .83), star(0, -1.81, .76), star(.92, -1.07, .8),
            star(1.12, .51, .9), star(-2.41, 1.28, .93), star(2.41, 1.28, .94),
            star(-1.72, -1.86, .69), star(1.72, -1.86, .7)
        }, new int[][]{{0,1},{1,2},{2,3},{3,4},{4,5},{5,6},{6,1},{2,7},{6,8},{3,9},{5,10}}),

        // Swept ears and a stepped jaw. Two offset square eyes meet the temples,
        // and a crooked smile runs into the higher cheek.
        chart("mask", "The Mask", false, 345, -20, new float[][]{
            star(-2, 2.18, .97), star(-.78, 1.42, .74), star(.58, 1.42, .72), star(2.24, 1.93, .93),
            star(2.08, .45, .75), star(2.08, -.78, .7), star(1.51, -.78, .84), star(1.51, -1.56, .7),
            star(.65, -2.1, .82), star(-.76, -2.1, .78), star(-1.47, -1.39, .73),
            star(-2.05, -1.39, .8), star(-2.05, .78, .74),
            star(-1.4, .78, .93), star(-.55, .78, 1), star(-.55, -.07, .87), star(-1.4, -.07, .83),
            star(.46, .45, .98), star(1.25, .45, .92), star(1.25, -.34, .84), star(.46, -.34, .88),
            star(-1.04, -.74, .88), star(-.45, -1.22, .77), star(.43, -1.22, .82)
        }, new int[][]{
            {0,1},{1,2},{2,3},{3,4},{4,5},{5,6},{6,7},{7,8},{8,9},{9,10},{10,11},{11,12},{12,0},
            {12,13},{13,14},{14,15},{15,16},{16,13}, {4,18},{17,18},{18,19},{19,20},{20,17},
            {21,22},{22,23},{23,6}
        })
    );
}
