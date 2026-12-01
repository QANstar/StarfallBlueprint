package cn.starfall.blueprint;

/** Model pixels share one world scale across the cabin, rider and chassis. */
public record BestMechSize(float width, float height, int cabinRoofY) {
    public static final float SCALE = 1.6f;
    public static final float PIXEL = SCALE / 16;
    public static final int CABIN_HEIGHT = 21;
    public static final int CABIN_FORWARD = 4;
    public static final BestMechSize ENGINEERING = new BestMechSize(4.4f, 5.65f, -30);
    public static final BestMechSize COMBAT = new BestMechSize(4.4f, 6.8f, -36);
    public static final BestMechSize UNIVERSAL = new BestMechSize(4.8f, 7.65f, -42);

    public float seatHeight() { return (24 - cabinRoofY - CABIN_HEIGHT) * PIXEL + .08f; }

    public static BestMechSize of(String platform) {
        return switch (platform) {
            case BestMechProgression.UNIVERSAL -> UNIVERSAL;
            case BestMechProgression.COMBAT -> COMBAT;
            default -> ENGINEERING;
        };
    }
}
