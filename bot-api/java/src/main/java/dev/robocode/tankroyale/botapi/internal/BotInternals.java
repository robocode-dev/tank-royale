package dev.robocode.tankroyale.botapi.internal;

import dev.robocode.tankroyale.botapi.Bot;
import dev.robocode.tankroyale.botapi.BotException;
import dev.robocode.tankroyale.botapi.events.*;

import java.util.concurrent.Callable;

import static dev.robocode.tankroyale.botapi.Constants.MAX_SPEED;
import static java.lang.Math.abs;

public final class BotInternals implements IStopResumeListener {

    private final Bot bot;
    private final BaseBotInternals baseBotInternals;

    private double previousDirection;
    private double previousGunDirection;
    private double previousRadarDirection;
    private double previousGunTurnMade;
    private double previousRadarTurnMade;

    private volatile Orders orders = new Orders();
    private volatile Orders sentOrders = new Orders(); // the server made the turn in the next tick with these
    private volatile Orders savedOrders = orders; // what a stopped bot resumes with

    public BotInternals(Bot bot, BaseBotInternals baseBotInternals) {
        this.bot = bot;
        this.baseBotInternals = baseBotInternals;

        baseBotInternals.setStopResumeHandler(this);
        baseBotInternals.setSendIntentHandler(() -> sentOrders = orders.copy());

        // Bot events have higher priorities than BaseBot events, meaning that these events will be executed first
        var instantEventHandlers = baseBotInternals.getInstantEventHandlers();

        // Priority 110 ensures processTurn() runs BEFORE BaseBotInternals.onNextTurn (priority 100)
        // which calls notifyAll() to wake up the bot thread. This prevents a race condition
        // where the bot thread wakes up before turnRemaining/distanceRemaining are updated.
        instantEventHandlers.onNextTurn.subscribe(this::onNextTurn, 110);

        // Stop the previous bot thread before BaseBotInternals.onRoundStarted (priority 100)
        // clears the previous tick and event queue. Otherwise a custom-event condition still
        // running on the old thread can read state after the tick is cleared.
        instantEventHandlers.onRoundStarted.subscribe(e -> {
            baseBotInternals.stopThread();
            baseBotInternals.invalidateThreadOwnership();
        }, 110);
        // Start the replacement only after BaseBotInternals.onRoundStarted has reset state. A
        // replacement started too early can observe the previous round's tick as its first tick.
        instantEventHandlers.onRoundStarted.subscribe(e -> baseBotInternals.startThread(bot), 90);

        instantEventHandlers.onGameAborted.subscribe(e -> onGameAborted(), 100);
        instantEventHandlers.onRoundEnded.subscribe(e -> onRoundEnded(), 90);
        instantEventHandlers.onGameEnded.subscribe(this::onGameEnded, 90);
        instantEventHandlers.onDisconnected.subscribe(this::onDisconnected, 90);
        instantEventHandlers.onDeath.subscribe(e -> onDeath(), 90);
        instantEventHandlers.onHitWall.subscribe(e -> onHitWall(), 90);
        instantEventHandlers.onHitBot.subscribe(this::onHitBot, 90);
    }

    private void onNextTurn(TickEvent e) {
        if (e.getTurnNumber() == 1) {
            onFirstTurn();
        }
        processTurn();
    }

    private void onFirstTurn() {
        clearRemaining();
    }

    private void clearRemaining() {
        orders = new Orders();
        sentOrders = new Orders(); // the bot has not sent any yet

        previousDirection = bot.getDirection();
        previousGunDirection = bot.getGunDirection();
        previousRadarDirection = bot.getRadarDirection();
        previousGunTurnMade = baseBotInternals.getGunTurnMade();
        previousRadarTurnMade = baseBotInternals.getRadarTurnMade();
    }

    private void onGameAborted() {
        baseBotInternals.stopThread();
    }

    private void onRoundEnded() {
        baseBotInternals.stopThread();
    }

    private void onGameEnded(GameEndedEvent e) {
        baseBotInternals.stopThread();
    }

    private void onDisconnected(DisconnectedEvent e) {
        baseBotInternals.stopThread();
    }

    private void processTurn() {
        // No movement is possible when the bot has become disabled
        if (bot.isDisabled()) {
            clearRemaining();
        } else {
            countTurn();
            applyOrders();
        }
    }

    /** Counts what the server made in the turn that has ended. It made the orders in the last intent it got. */
    private void countTurn() {
        double bodyTurn = bot.calcDeltaAngle(bot.getDirection(), previousDirection);
        double gunTurn = bot.calcDeltaAngle(bot.getGunDirection(), previousGunDirection);
        double radarTurn = bot.calcDeltaAngle(bot.getRadarDirection(), previousRadarDirection);
        previousDirection = bot.getDirection();
        previousGunDirection = bot.getGunDirection();
        previousRadarDirection = bot.getRadarDirection();

        // What the body and gun carry the parts above them is not a part of the turn that the bot has asked for
        double requestedGunTurn = baseBotInternals.getRequestedGunTurn(bodyTurn, gunTurn, previousGunTurnMade);
        double requestedRadarTurn =
                baseBotInternals.getRequestedRadarTurn(bodyTurn, gunTurn, radarTurn, previousRadarTurnMade);
        previousGunTurnMade = baseBotInternals.getGunTurnMade();
        previousRadarTurnMade = baseBotInternals.getRadarTurnMade();

        var made = sentOrders;
        made.turn.countTurn(bodyTurn);
        made.gunTurn.countTurn(requestedGunTurn);
        made.radarTurn.countTurn(requestedRadarTurn);
        countMove(made.move);
    }

    /** Sets what the next intent asks for from what is left of the orders. */
    private void applyOrders() {
        Orders current;
        do {
            current = orders;
            apply(current);
        } while (current != orders); // the bot stopped or resumed in the meantime
    }

    private void apply(Orders current) {
        baseBotInternals.setTurnRate(current.turn.getRate());
        baseBotInternals.setGunTurnRate(current.gunTurn.getRate());
        baseBotInternals.setRadarTurnRate(current.radarTurn.getRate());
        applyMove(current.move);
    }

    private void applyMove(Order move) {
        if (move.isContinuous()) {
            baseBotInternals.setTargetSpeed(move.getRate());
        } else if (Double.isInfinite(move.remaining)) {
            baseBotInternals.setTargetSpeed(move.remaining > 0 ? MAX_SPEED : -MAX_SPEED);
        } else {
            setNewTargetSpeed(move.remaining);
        }
    }

    private void onHitWall() {
        endMove();
    }

    private void onHitBot(HitBotEvent e) {
        if (e.isRammed()) {
            endMove();
        }
    }

    /** A bot that is late may already have a new order. The collision did not come from that one, so it goes on. */
    private void endMove() {
        sentOrders.move.remaining = 0;
    }

    private void onDeath() {
        baseBotInternals.stopThread();
    }

    public void setTurnRate(double turnRate) {
        orders.turn = Order.continuous(turnRate);
        baseBotInternals.setTurnRate(turnRate);
    }

    public void setGunTurnRate(double gunTurnRate) {
        orders.gunTurn = Order.continuous(gunTurnRate);
        baseBotInternals.setGunTurnRate(gunTurnRate);
    }

    public void setRadarTurnRate(double radarTurnRate) {
        orders.radarTurn = Order.continuous(radarTurnRate);
        baseBotInternals.setRadarTurnRate(radarTurnRate);
    }

    public double getDistanceRemaining() {
        return orders.move.remaining;
    }

    public double getTurnRemaining() {
        return orders.turn.remaining;
    }

    public double getGunTurnRemaining() {
        return orders.gunTurn.remaining;
    }

    public double getRadarTurnRemaining() {
        return orders.radarTurn.remaining;
    }

    public void setTargetSpeed(double targetSpeed) {
        orders.move = Order.continuous(targetSpeed);
        baseBotInternals.setTargetSpeed(targetSpeed);
    }

    public void setForward(double distance) {
        if (Double.isNaN(distance)) {
            throw new IllegalArgumentException("'distance' cannot be NaN");
        }
        setNewTargetSpeed(distance);
        orders.move = Order.of(distance);
    }

    public void forward(double distance) {
        if (bot.isStopped()) {
            bot.go(); // skip turn by doing nothing in the turn
        } else {
            setForward(distance);
            waitFor(() -> getDistanceRemaining() == 0 && bot.getSpeed() == 0);
        }
    }

    public void setTurnLeft(double degrees) {
        orders.turn = Order.of(degrees);
        baseBotInternals.setTurnRate(degrees);
    }

    public void turnLeft(double degrees) {
        if (bot.isStopped()) {
            bot.go(); // skip turn by doing nothing in the turn
        } else {
            setTurnLeft(degrees);
            waitFor(() -> getTurnRemaining() == 0);
        }
    }

    public void setTurnGunLeft(double degrees) {
        orders.gunTurn = Order.of(degrees);
        baseBotInternals.setGunTurnRate(degrees);
    }

    public void turnGunLeft(double degrees) {
        if (bot.isStopped()) {
            bot.go(); // skip turn by doing nothing in the turn
        } else {
            setTurnGunLeft(degrees);
            waitFor(() -> getGunTurnRemaining() == 0);
        }
    }

    public void setTurnRadarLeft(double degrees) {
        orders.radarTurn = Order.of(degrees);
        baseBotInternals.setRadarTurnRate(degrees);
    }

    public void turnRadarLeft(double degrees) {
        if (bot.isStopped()) {
            bot.go(); // skip turn by doing nothing in the turn
        } else {
            setTurnRadarLeft(degrees);
            waitFor(() -> getRadarTurnRemaining() == 0);
        }
    }

    public void fire(double firepower) {
        bot.setFire(firepower);
        bot.go();
    }

    public void rescan() {
        bot.setRescan();
        baseBotInternals.runInterruptibleBy(ScannedBotEvent.class, bot::go);
    }

    public void waitFor(Callable<Boolean> condition) {
        do {
            bot.go();
        } while (baseBotInternals.isRunning() && hasTurn() && !call(condition));
    }

    /**
     * Before a round's first turn, only a handler outside the queue can wait. That handler holds back the turn it would
     * wait for, so it must not.
     */
    private boolean hasTurn() {
        return baseBotInternals.getCurrentTickOrNull() != null;
    }

    private boolean call(Callable<Boolean> condition) {
        try {
            return condition.call();
        } catch (Exception ex) {
            throw new BotException("Condition could not be computed", ex);
        }
    }

    public void stop(boolean overwrite) {
        baseBotInternals.setStop(overwrite);
        bot.go();
    }

    public void resume() {
        baseBotInternals.setResume();
        bot.go();
    }

    public void onStop() {
        savedOrders = orders;
        orders = new Orders();
    }

    public void onResume() {
        orders = savedOrders;
        applyOrders();
    }

    /** The speed for a move over a distance depends on the maximum speed. */
    public void onMaxSpeedChanged() {
        applyMove(orders.move);
    }

    private void countMove(Order move) {
        if (move.isContinuous() || Double.isInfinite(move.remaining)) {
            return;
        }
        double distance = move.remaining;
        double speed = bot.getSpeed();

        // This is Nat Pavasant's method described here:
        // https://robowiki.net/wiki/User:Positive/Optimal_Velocity#Nat.27s_updateMovement

        // If we are over-driving our distance, and we are now at speed=0, then we stopped
        if (Order.isNearZero(speed) && move.isOverDriving) {
            distance = 0;
            move.isOverDriving = false;
        }

        // the overdrive flag
        if (Math.signum(distance * speed) != -1) {
            move.isOverDriving = baseBotInternals.getDistanceTraveledUntilStop(speed) > abs(distance);
        }

        move.remaining = distance - speed;
    }

    private void setNewTargetSpeed(double distance) {
        baseBotInternals.setTargetSpeed(baseBotInternals.getNewTargetSpeed(bot.getSpeed(), distance));
    }

    /** What the bot has asked its body, gun and radar to do. It stands still until it asks for something. */
    private static final class Orders {
        volatile Order move = Order.continuous(0);
        volatile Order turn = Order.of(0);
        volatile Order gunTurn = Order.of(0);
        volatile Order radarTurn = Order.of(0);

        /** Holds the same orders, so what is counted in the copy is counted here as well. */
        Orders copy() {
            var copy = new Orders();
            copy.move = move;
            copy.turn = turn;
            copy.gunTurn = gunTurn;
            copy.radarTurn = radarTurn;
            return copy;
        }
    }

    /** A move or turn that the bot has asked for, either until an amount is made or at a rate until it asks for another. */
    private static final class Order {
        private final Double continuousRate;
        volatile double remaining;
        boolean isOverDriving; // only used for a move

        private Order(Double continuousRate, double remaining) {
            this.continuousRate = continuousRate;
            this.remaining = remaining;
        }

        static Order of(double amount) {
            return new Order(null, amount);
        }

        static Order continuous(double rate) {
            return new Order(rate, rate > 0 ? Double.POSITIVE_INFINITY : rate < 0 ? Double.NEGATIVE_INFINITY : 0);
        }

        boolean isContinuous() {
            return continuousRate != null;
        }

        /** The rate to ask for. The base internals limit it. */
        double getRate() {
            return isContinuous() ? continuousRate : remaining;
        }

        @SuppressWarnings("NonAtomicOperationOnVolatileField") // only the thread that takes the ticks counts
        void countTurn(double made) {
            if (abs(remaining) <= abs(made)) {
                remaining = 0;
            } else {
                remaining -= made;
                if (isNearZero(remaining)) {
                    remaining = 0;
                }
            }
        }

        static boolean isNearZero(double value) {
            return abs(value) < .00001;
        }
    }
}
