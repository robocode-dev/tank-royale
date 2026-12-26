import {afterEach, describe, expect, it, vi} from 'vitest';
import {Battle} from '../src/battle.js';
import {Connection, type ConnectionState, type ServerAddress} from '../src/connection.js';
import {bot, bullet, killed, SETUP, TestServer, tick} from './server.js';

const cleanUp: (() => unknown)[] = [];
afterEach(async () => {
  for (const action of cleanUp.splice(0).reverse()) await action();
});

async function startServer(options?: Parameters<typeof TestServer.start>[0]) {
  const server = await TestServer.start(options);
  let isStopped = false;
  const stop = async () => {
    if (!isStopped) await server.stop();
    isStopped = true;
  };
  cleanUp.push(stop);
  return {server, stop};
}

function follow(address: ServerAddress) {
  const battle = new Battle();
  const states: ConnectionState[] = [];
  const connection = new Connection(address, {
    onState: state => states.push(state),
    onMessage: message => battle.receive(message),
  });
  cleanUp.push(() => connection.close());
  return {battle, states, connection};
}

const until = (check: () => void) => vi.waitFor(check, {timeout: 6000, interval: 10});

describe('a battle on a server', () => {
  it('WEB-002: shows a battle turn by turn from start to results', async () => {
    const {server} = await startServer();
    const {battle, states} = follow({url: server.url});
    await until(() => expect(states).toEqual(['connecting', 'connected']));

    server.send({
      type: 'GameStartedEventForObserver', gameSetup: SETUP,
      participants: [{id: 1, name: 'Walls', version: '1.0'}, {id: 2, name: 'Crazy', version: '2.0'}],
    });
    server.send(tick(1), tick(2, {
      botStates: [bot(1, {x: 108, energy: 97.5}), bot(2)],
      bulletStates: [bullet(7, {x: 320, y: 310})],
      events: [{type: 'BulletFiredEvent', bullet: bullet(7)}],
    }));
    await until(() => expect(battle.latest?.number).toBe(2));
    expect(battle).toMatchObject({phase: 'running', round: 1, setup: SETUP});
    expect(battle.names.get(1)?.name).toBe('Walls');
    expect(battle.latest!.bots[0]).toMatchObject({x: 108, energy: 97.5});
    expect(battle.latest!.bullets[0]).toMatchObject({id: 7, x: 320, y: 310});
    expect(battle.latest!.happenings).toEqual([{kind: 'fire', x: 300, y: 300, botId: 1, power: 1}]);

    server.send(tick(3, {botStates: [bot(1)], events: [killed(2)]}), tick(1, {roundNumber: 2}));
    await until(() => expect(battle.round).toBe(2));
    expect(battle.turns).toHaveLength(1);

    server.send({type: 'GameEndedEventForObserver', numberOfRounds: 2, results: [
      {id: 1, name: 'Walls', version: '1.0', rank: 1, totalScore: 120}]});
    await until(() => expect(battle.phase).toBe('ended'));
    expect(battle.results[0]?.name).toBe('Walls');
  });

  it('WEB-003: shows a battle that began before the page was opened with its arena and names', async () => {
    const {server} = await startServer({gameSetup: SETUP});
    const {battle, states} = follow({url: server.url});
    await until(() => expect(states).toContain('connected'));
    expect(battle.phase).toBe('none'); // the greeting tells of the latest battle, running or not
    server.send(tick(608, {roundNumber: 2, botStates: [bot(1, {name: 'Walls'}), bot(4, {name: 'Fire'})]}));
    await until(() => expect(battle.latest?.number).toBe(608));
    expect(battle).toMatchObject({phase: 'running', round: 2, setup: SETUP});
    expect([...battle.names.values()].map(({name}) => name)).toEqual(['Walls', 'Fire']);
  });

  it('WEB-004: knows when there is no battle', async () => {
    const {server} = await startServer();
    const {battle, states} = follow({url: server.url});
    await until(() => expect(states).toContain('connected'));
    expect(battle.phase).toBe('none');
    server.send(tick(1), {type: 'GameAbortedEvent'});
    await until(() => expect(battle.phase).toBe('aborted'));
  });

  it('WEB-004: connects by itself when the server comes back', async () => {
    const first = await startServer();
    const {states} = follow({url: first.server.url});
    await until(() => expect(states.at(-1)).toBe('connected'));
    await first.stop();
    await until(() => expect(states.at(-1)).toBe('lost'));
    const second = await startServer({port: first.server.port});
    await until(() => expect(states.at(-1)).toBe('connected'));
    expect(second.server.handshakes).toHaveLength(1);
  });

  it('WEB-004: does not count as connected and does not try again when the secret is wrong', async () => {
    const {server} = await startServer({secret: 'right'});
    const {states} = follow({url: server.url, secret: 'wrong'});
    await until(() => expect(states).toEqual(['connecting', 'refused']));
    await new Promise(resolve => setTimeout(resolve, 2300));
    expect(server.handshakes).toHaveLength(1);
  });

  it('WEB-001: uses the secret it was given', async () => {
    const {server} = await startServer({secret: 'right'});
    const {states} = follow({url: server.url, secret: 'right'});
    await until(() => expect(states).toEqual(['connecting', 'connected']));
    expect(server.handshakes[0]).toMatchObject({type: 'ObserverHandshake', sessionId: 'session', secret: 'right'});
  });

  it('WEB-007: hears nothing more after it is closed', async () => {
    const {server} = await startServer();
    const {battle, states, connection} = follow({url: server.url});
    await until(() => expect(states).toContain('connected'));
    connection.close();
    server.send(tick(1));
    await new Promise(resolve => setTimeout(resolve, 100));
    expect(battle.phase).toBe('none');
    expect(states.at(-1)).toBe('connected');
  });
});
