/**
 * Stands in for the payment gateway's hosted card fields, the model's Tokenize Card call.
 *
 * In production the guest's browser sends their card details straight to the gateway, which
 * returns a token, so the card never reaches the hotel's system. There is no gateway here, so this
 * mints a token in the browser instead. The card number never leaves this function, and only the
 * token is sent with Book Room. That matches the real flow.
 *
 * Like a real gateway, it has test cards. The outcome rides in the token, and the hotel's
 * simulated gateway (SimulatedPaymentGateway in hotel-integration) reads it back:
 *
 *   4242 4242 4242 4242  approved throughout
 *   4000 0000 0000 0002  hold declined, so Book Room refuses with card-declined
 *   4000 0000 0000 9995  hold placed, but settlement is declined at checkout
 *
 * Any other number is approved.
 */

export const TEST_CARDS = [
  { number: '4242 4242 4242 4242', outcome: 'Approved' },
  { number: '4000 0000 0000 0002', outcome: 'Declined at booking' },
  { number: '4000 0000 0000 9995', outcome: 'Declined at checkout' },
] as const

export interface CardDetails {
  cardNumber: string
  expiryMonth: number
  expiryYear: number
  cvc: string
}

/** Returns a card token, or throws with a message the screen can show for a card that isn't usable. */
export function tokenizeCard(card: CardDetails): string {
  const digits = card.cardNumber.replace(/\D/g, '')
  if (digits.length < 12 || digits.length > 19) {
    throw new Error('Enter a card number')
  }
  if (!(card.expiryMonth >= 1 && card.expiryMonth <= 12) || !(card.expiryYear >= 2000)) {
    throw new Error('Enter the card’s expiry date')
  }
  if (!/^\d{3,4}$/.test(card.cvc)) {
    throw new Error('Enter the card’s security code')
  }
  const outcome = digits.endsWith('0002') ? 'decline' : digits.endsWith('9995') ? 'settlefail' : 'ok'
  return `tok_sim_${outcome}_${crypto.randomUUID()}`
}
