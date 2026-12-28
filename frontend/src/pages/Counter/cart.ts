// Counter cart rules. Pure functions: no React, DOM or network. Money is whole paise.

import type { LineType, Pooja } from '../../types/api';
import { isValidDate, parseRupeesToPaise } from '../../utils/format';

/** Each value has a message under `counter.errors.*`. */
export type CartError =
  | 'quantity'
  | 'amount'
  | 'amountFixed'
  | 'nakshatra'
  | 'date'
  | 'inactive'
  | 'tooLarge'
  | 'lineNotFound';

export interface CartLine {
  /** Stable within one cart; use as the React key. */
  key: number;
  type: LineType;
  /** Null for a donation. */
  poojaId: number | null;
  /** Null for a donation: the UI shows its own donation label. */
  names: { en: string; ml: string } | null;
  unitPricePaise: number;
  /** True for donations and variable-amount items. */
  amountEditable: boolean;
  requiresNakshatra: boolean;
  quantity: number;
  /** As typed; empty when not given. Trim before sending. */
  devoteeName: string;
  nakshatraId: number | null;
  /** yyyy-MM-dd */
  poojaDate: string;
}

export interface Cart {
  lines: readonly CartLine[];
  nextKey: number;
}

export type CartResult = { ok: true; cart: Cart } | { ok: false; error: CartError };

export interface LineDetails {
  poojaDate: string;
  devoteeName?: string;
  nakshatraId?: number | null;
}

/** The server holds quantities in a 32-bit integer. */
const MAX_QUANTITY = 2_147_483_647;

export const EMPTY_CART: Cart = { lines: [], nextKey: 1 };

const fail = (error: CartError): CartResult => ({ ok: false, error });

function isAmount(paise: number): boolean {
  return Number.isSafeInteger(paise) && paise > 0;
}

function isQuantity(quantity: number): boolean {
  return Number.isInteger(quantity) && quantity > 0 && quantity <= MAX_QUANTITY;
}

function isNakshatra(id: number | null): boolean {
  return id === null || (Number.isInteger(id) && id >= 1 && id <= 27);
}

/** Typed rupees -> paise above zero, or null. */
export function parseAmountPaise(input: string): number | null {
  const paise = parseRupeesToPaise(input);
  return paise !== null && paise > 0 ? paise : null;
}

/** Typed quantity -> positive whole number, or null. */
export function parseQuantity(input: string): number | null {
  const text = input.trim();
  const quantity = /^\d+$/.test(text) ? Number(text) : 0;
  return isQuantity(quantity) ? quantity : null;
}

export function lineAmountPaise(line: CartLine): number {
  return line.unitPricePaise * line.quantity;
}

export function cartTotalPaise(cart: Cart): number {
  return cart.lines.reduce((total, line) => total + lineAmountPaise(line), 0);
}

export function isMissingNakshatra(line: CartLine): boolean {
  return line.requiresNakshatra && line.nakshatraId === null;
}

/** Every change ends here, so no line amount or total can lose exactness. */
function withLines(cart: Cart, lines: readonly CartLine[], nextKey = cart.nextKey): CartResult {
  const next = { lines, nextKey };
  const exact =
    lines.every((line) => Number.isSafeInteger(lineAmountPaise(line))) &&
    Number.isSafeInteger(cartTotalPaise(next));
  return exact ? { ok: true, cart: next } : fail('tooLarge');
}

type NewLine = Omit<CartLine, 'key' | 'devoteeName' | 'nakshatraId' | 'poojaDate' | 'quantity'>;

function addLine(cart: Cart, item: NewLine, details: LineDetails, quantity: number): CartResult {
  const devoteeName = (details.devoteeName ?? '').trim();
  const nakshatraId = details.nakshatraId ?? null;
  if (!isQuantity(quantity)) return fail('quantity');
  if (!isAmount(item.unitPricePaise)) return fail('amount');
  if (!isNakshatra(nakshatraId)) return fail('nakshatra');
  if (!isValidDate(details.poojaDate)) return fail('date');

  // Donations always stay separate lines.
  const same = cart.lines.find(
    (line) =>
      item.type === 'POOJA' &&
      line.type === 'POOJA' &&
      line.poojaId === item.poojaId &&
      line.unitPricePaise === item.unitPricePaise &&
      line.devoteeName.trim() === devoteeName &&
      line.nakshatraId === nakshatraId &&
      line.poojaDate === details.poojaDate,
  );
  if (same) {
    return setQuantity(cart, same.key, same.quantity + quantity);
  }
  const line: CartLine = {
    ...item,
    key: cart.nextKey,
    quantity,
    devoteeName,
    nakshatraId,
    poojaDate: details.poojaDate,
  };
  return withLines(cart, [...cart.lines, line], cart.nextKey + 1);
}

/** `unitPricePaise` is accepted only for variable-amount items (catalog price if omitted). */
export function addPooja(
  cart: Cart,
  pooja: Pooja,
  details: LineDetails & { quantity?: number; unitPricePaise?: number },
): CartResult {
  if (!pooja.active) return fail('inactive');
  if (
    !pooja.variableAmount &&
    details.unitPricePaise !== undefined &&
    details.unitPricePaise !== pooja.pricePaise
  ) {
    return fail('amountFixed');
  }
  return addLine(
    cart,
    {
      type: 'POOJA',
      poojaId: pooja.id,
      names: { en: pooja.nameEn, ml: pooja.nameMl },
      unitPricePaise: details.unitPricePaise ?? pooja.pricePaise,
      amountEditable: pooja.variableAmount,
      requiresNakshatra: pooja.requiresNakshatra,
    },
    details,
    details.quantity ?? 1,
  );
}

export function addDonation(
  cart: Cart,
  details: LineDetails & { unitPricePaise: number },
): CartResult {
  return addLine(
    cart,
    {
      type: 'DONATION',
      poojaId: null,
      names: null,
      unitPricePaise: details.unitPricePaise,
      amountEditable: true,
      requiresNakshatra: false,
    },
    details,
    1,
  );
}

function updateLine(cart: Cart, key: number, change: Partial<CartLine>): CartResult {
  if (!cart.lines.some((line) => line.key === key)) return fail('lineNotFound');
  return withLines(
    cart,
    cart.lines.map((line) => (line.key === key ? { ...line, ...change } : line)),
  );
}

export function setQuantity(cart: Cart, key: number, quantity: number): CartResult {
  return isQuantity(quantity) ? updateLine(cart, key, { quantity }) : fail('quantity');
}

export function setUnitPrice(cart: Cart, key: number, unitPricePaise: number): CartResult {
  if (cart.lines.find((line) => line.key === key)?.amountEditable === false) {
    return fail('amountFixed');
  }
  return isAmount(unitPricePaise) ? updateLine(cart, key, { unitPricePaise }) : fail('amount');
}

export function setDevoteeName(cart: Cart, key: number, devoteeName: string): CartResult {
  return updateLine(cart, key, { devoteeName });
}

export function setNakshatra(cart: Cart, key: number, nakshatraId: number | null): CartResult {
  return isNakshatra(nakshatraId) ? updateLine(cart, key, { nakshatraId }) : fail('nakshatra');
}

export function removeLine(cart: Cart, key: number): Cart {
  return { ...cart, lines: cart.lines.filter((line) => line.key !== key) };
}

/** Keys keep counting up, so a new line never reuses an old React key. */
export function clearCart(cart: Cart): Cart {
  return { ...cart, lines: [] };
}
