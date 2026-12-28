import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { BaseBot } from "../src/BaseBot.js";
import { BotInfo } from "../src/BotInfo.js";
import type { Droid } from "../src/Droid.js";
import type { TeamMessageEvent } from "../src/events/TeamMessageEvent.js";
import { BaseBotInternals } from "../src/internal/BaseBotInternals.js";
import { EventMapper } from "../src/mapper/EventMapper.js";
import { MessageType } from "../src/protocol/MessageType.js";
import type { TeamMessage, TickEventForBot } from "../src/protocol/schema.js";
import { TeamMessageBatch } from "../src/TeamMessageBatch.js";
import { MockedServer } from "./test_utils/MockedServer.js";

const info = new BotInfo("Member", "1.0", ["A"], null, null, [], [], null, null, null);

class DroidBot extends BaseBot implements Droid {
  readonly isDroid = true;
}

let server: MockedServer;

beforeEach(async () => {
  // Without worker threads the bot runs on the main thread, where the test can see it
  vi.spyOn(BaseBotInternals.prototype as any, "_importWorkerThreads").mockResolvedValue(null);
  server = new MockedServer();
  await server.start();
});

afterEach(async () => {
  await server.stop();
  vi.restoreAllMocks();
});

describe("TBA-140", () => {
  it("Unit Positive: a bot with isDroid = true joins as a droid", async () => {
    new DroidBot(info, server.serverUrl).start();
    await server.awaitBotHandshake(5000);
    expect(server.getBotHandshake()?.isDroid).toBe(true);
  });

  it("Unit Negative: a bot without isDroid joins as an ordinary bot", async () => {
    new BaseBot(info, server.serverUrl).start();
    await server.awaitBotHandshake(5000);
    expect(server.getBotHandshake()?.isDroid).toBe(false);
  });
});

/** What a bot gets when this text and type arrive in its tick. */
function arrive(message: string, messageType: string): unknown {
  const tick = {
    type: MessageType.TickEventForBot, turnNumber: 2, roundNumber: 1, bulletStates: [],
    botState: { energy: 100 },
    events: [{ type: MessageType.TeamMessageEvent, turnNumber: 2, message, messageType, senderId: 1 }],
  } as unknown as TickEventForBot;
  return (EventMapper.map(tick, 2).events[0] as TeamMessageEvent).message;
}

/** What a teammate gets when a bot sends the message: it is taken from the intent and put into the teammate's tick. */
async function deliver(send: (bot: BaseBot) => void): Promise<unknown> {
  class Sender extends BaseBot {
    override onTick() {
      send(this);
      this.go();
    }
  }
  new Sender(info, server.serverUrl).start();
  await server.awaitBotHandshake(5000);
  server.sendGameStarted(1, ["classic"], [1, 2]);
  server.sendRoundStarted();
  server.sendTick(1);
  await server.awaitBotIntent(5000);
  const sent = (server.getBotIntent()!.teamMessages as TeamMessage[])[0]!;
  return arrive(sent.message, sent.messageType);
}

describe("TBA-141", () => {
  const point = { type: "Point", x: 1.5, y: -2 };

  it.each([
    ["a text", "attack"],
    ["an empty text", ""],
    ["a text made by JSON.stringify", JSON.stringify(point)],
    ["an object", point],
    ["a number", 42],
    ["a list", ["left", 3, point]],
  ])("Unit Positive: %s arrives as it was sent", async (_name, message) => {
    expect(await deliver((bot) => bot.broadcastTeamMessage(message))).toEqual(message);
  });

  it("Unit Negative: text that is not JSON, which a bot in another language can send, is kept and the turn goes on", () => {
    expect(arrive('{"x":NaN}', "Point")).toBe('{"x":NaN}');
    const batch = { messages: [{ message: "NaN", messageType: "double" }, { message: "7", messageType: "int" }] };
    expect((arrive(JSON.stringify(batch), "team-message-batch-v1") as TeamMessageBatch).messages).toEqual(["NaN", 7]);
  });

  it("Unit Positive: the messages of a batch arrive as they were sent", async () => {
    const messages = ["attack", point, 42, ["left", 3]];
    const arrived = await deliver((bot) => bot.broadcastTeamMessageBatch(messages));
    expect(arrived).toBeInstanceOf(TeamMessageBatch);
    expect((arrived as TeamMessageBatch).messages).toEqual(messages);
  });
});
