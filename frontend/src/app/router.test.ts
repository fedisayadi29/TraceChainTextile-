import { describe, expect, it } from 'vitest';
import { parseRoute } from './router';

describe('routage côté client', () => {
  it.each([
    ['/', { name: 'lots' }],
    ['/lots', { name: 'lots' }],
    ['/login', { name: 'login' }],
    ['/products/', { name: 'products' }],
    ['/lots/42', { name: 'lot', lotId: 42 }],
    ['/p/LOT-2026-004', { name: 'public', lotCode: 'LOT-2026-004' }],
    ['/lots/abc', { name: 'notFound' }],
    ['/admin', { name: 'notFound' }],
  ])('%s', (path, expected) => {
    expect(parseRoute(path)).toEqual(expected);
  });
});
