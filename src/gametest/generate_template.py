"""Regenerate the committed GameTest arenas without third-party NBT libraries.
Run manually with Python 3; this is NOT required by Gradle or by GameTest.
"""
import gzip
import struct
from pathlib import Path


def text(value):
    raw = value.encode('utf-8')
    return struct.pack('>H', len(raw)) + raw


def named(kind, name, payload):
    return bytes([kind]) + text(name) + payload


def integer(value):
    return struct.pack('>i', value)


def int_list(values):
    return b'\x03' + integer(len(values)) + b''.join(integer(v) for v in values)


def compounds(values):
    return b'\x0a' + integer(len(values)) + b''.join(values)


def write_arena(name, width, height, depth):
    floor = []
    for x in range(width):
        for z in range(depth):
            floor.append(named(9, 'pos', int_list([x, 0, z]))
                         + named(3, 'state', integer(0)) + b'\x00')
    root = named(3, 'DataVersion', integer(3465))
    root += named(9, 'size', int_list([width, height, depth]))
    root += named(9, 'palette', compounds([named(8, 'Name', text('minecraft:stone')) + b'\x00']))
    root += named(9, 'blocks', compounds(floor))
    root += named(9, 'entities', compounds([]))
    root += b'\x00'
    output = Path(__file__).parent / 'resources/data/thekerllos/structures' / f'{name}.nbt'
    output.parent.mkdir(parents=True, exist_ok=True)
    # Fixed timestamp makes regeneration deterministic.
    output.write_bytes(gzip.compress(named(10, '', root), mtime=0))
    print(f'{output}: {len(floor)} floor blocks, size {width}x{height}x{depth}')


write_arena('ability_arena', 48, 7, 48)
write_arena('small_arena', 17, 9, 15)
write_arena('medium_arena', 9, 7, 9)
write_arena('compact_arena', 5, 6, 5)
write_arena('tree_arena', 32, 32, 32)
write_arena('tiny', 1, 2, 1)
