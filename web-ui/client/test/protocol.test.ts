import {readFileSync} from 'node:fs';
import ts from 'typescript';
import {describe, expect, it} from 'vitest';
import {parse} from 'yaml';

interface Schema {
  properties?: Record<string, unknown>;
  extends?: {$ref: string};
}

const SCHEMAS: Record<string, string> = {
  GameSetup: 'game-setup', ServerHandshake: 'server-handshake', Participant: 'participant', BotState: 'bot-state-with-id',
  BulletState: 'bullet-state', TickEvent: 'tick-event-for-observer', GameStartedEvent: 'game-started-event-for-observer',
  Result: 'results-for-observer', GameEndedEvent: 'game-ended-event-for-observer',
};
const folder = new URL('../../../schema/schemas/', import.meta.url);

function propertiesOf(name: string): Set<string> {
  const schema = parse(readFileSync(new URL(name, folder), 'utf8')) as Schema;
  return new Set([...Object.keys(schema.properties ?? {}), ...schema.extends ? propertiesOf(schema.extends.$ref) : []]);
}

const source = ts.createSourceFile('protocol.ts',
  readFileSync(new URL('../src/protocol.ts', import.meta.url), 'utf8'), ts.ScriptTarget.Latest, true);
const interfaces = source.statements.filter(ts.isInterfaceDeclaration);
const names = (members: ts.NodeArray<ts.TypeElement>) => members.map(member => member.name!.getText());

/** The names after `type:` in the messages and events, such as `{type: 'BotDeathEvent'; victimId: number}`. */
const inlineTypes: ts.TypeLiteralNode[] = [];
source.forEachChild(function visit(node): void {
  if (ts.isTypeLiteralNode(node)) inlineTypes.push(node);
  node.forEachChild(visit);
});

describe('Unit: the protocol', () => {
  it('Unit: every part has a schema', () => {
    expect(interfaces.map(({name}) => name.text).sort()).toEqual(Object.keys(SCHEMAS).sort());
  });

  it.each(interfaces.map(part => [part.name.text, part] as const))('Unit: the names in %s are in its schema', (name, part) => {
    const known = propertiesOf(`${SCHEMAS[name]}.schema.yaml`);
    expect(names(part.members).filter(property => !known.has(property))).toEqual([]);
  });

  it('Unit: the names in the events are in their schemas', () => {
    expect(inlineTypes.length).toBeGreaterThan(8);
    for (const event of inlineTypes) {
      const type = /'(\w+)'/.exec(event.getText())![1]!;
      const file = type.replace(/(?<!^)[A-Z]/g, letter => `-${letter}`).toLowerCase();
      const known = propertiesOf(`${file}.schema.yaml`);
      expect(names(event.members).filter(property => !known.has(property)), type).toEqual([]);
    }
  });
});
