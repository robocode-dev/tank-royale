import dev.robocode.tankroyale.botapi.*;
import dev.robocode.tankroyale.botapi.events.*;
import dev.robocode.tankroyale.botapi.graphics.Color;

/** Writes a lot, in colors and to both outputs, to try the console of the web client on. */
public class Chatter extends Bot {

    private static final String RESET = "\u001b[0m";

    public static void main(String[] args) {
        new Chatter().start();
    }

    @Override
    public void run() {
        setBodyColor(Color.PURPLE);
        setTurretColor(Color.YELLOW);
        System.out.println("\u001b[1;93mI have a lot to say in round " + getRoundNumber() + RESET);
        for (int color = 0; color < 16; color++) {
            System.out.print("\u001b[" + (color < 8 ? 30 + color : 82 + color) + "mcolor " + color + RESET + (color % 4 == 3 ? "\n" : " "));
        }
        System.out.println("\u001b[1mbold" + RESET + " \u001b[3mitalic" + RESET + " \u001b[4munderlined" + RESET
                + " \u001b[30;103m on yellow " + RESET + " \u001b[38;2;255;128;0many color" + RESET);
        System.out.println("<b>This is not markup</b> & a line that is much too long for the console, so it has to go on below: "
                + "abcdefghijklmnopqrstuvwxyz".repeat(5));
        while (isRunning()) {
            setTurnRight(5);
            setForward(20);
            turnGunRight(20);
        }
    }

    @Override
    public void onTick(TickEvent event) {
        System.out.printf("\u001b[90m%s\u001b[0m at %.0f, %.0f with energy %.1f%n", "tick", getX(), getY(), getEnergy());
    }

    @Override
    public void onScannedBot(ScannedBotEvent event) {
        System.out.println("\u001b[36mscanned " + event.getScannedBotId() + RESET);
        fire(1);
    }

    @Override
    public void onHitByBullet(HitByBulletEvent event) {
        System.err.println("Hit by bot " + event.getBullet().getOwnerId() + "!");
    }

    @Override
    public void onHitWall(HitWallEvent event) {
        System.err.println("Ouch, a wall!");
        setBack(100);
    }
}
