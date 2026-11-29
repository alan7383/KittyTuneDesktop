# Minimal class-file reader: access flags, superclass and interfaces, enough to find which classes are
# interfaces that a library will implement through java.lang.reflect.Proxy.
import struct

def read(data):
    pos = 10
    count = struct.unpack('>H', data[8:10])[0]
    utf8, classes = {}, {}
    i = 1
    while i < count:
        tag = data[pos]
        if tag == 1:
            n = struct.unpack('>H', data[pos + 1:pos + 3])[0]
            utf8[i] = data[pos + 3:pos + 3 + n].decode('utf-8', 'replace'); pos += 3 + n
        elif tag == 7:
            classes[i] = struct.unpack('>H', data[pos + 1:pos + 3])[0]; pos += 3
        elif tag in (8, 16, 19, 20): pos += 3
        elif tag == 15: pos += 4
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18): pos += 5
        elif tag in (5, 6): pos += 9; i += 1
        else: raise ValueError('constant pool tag %d' % tag)
        i += 1
    access, this, sup, n = struct.unpack('>HHHH', data[pos:pos + 8])
    name = lambda idx: utf8.get(classes.get(idx), None)
    interfaces = [name(struct.unpack('>H', data[pos + 8 + 2 * k:pos + 10 + 2 * k])[0]) for k in range(n)]
    return {'access': access, 'name': name(this), 'super': name(sup) if sup else None, 'interfaces': interfaces,
            'is_interface': bool(access & 0x0200)}
