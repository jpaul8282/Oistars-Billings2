'use client';

import { useEffect, useRef, useState } from 'react';

interface StripePaymentElement {
  mount: (domElement: HTMLElement | string) => void;
  unmount: () => void;
  on?: (event: 'ready' | 'change', handler: () => void) => void;
}

interface StripeElementsInstance {
  create: (type: 'payment') => StripePaymentElement;
}

interface StripeJsInstance {
  elements: (options: {
    clientSecret: string;
    appearance?: { theme?: 'stripe' | 'night' | 'flat' };
  }) => StripeElementsInstance;
  confirmPayment: (options: {
    elements: StripeElementsInstance;
    confirmParams: {
      return_url: string;
    };
    redirect?: 'if_required' | 'always';
  }) => Promise<{
    error?: { message?: string };
    paymentIntent?: { id: string; status: string; amount: number; currency: string };
  }>;
}

declare global {
  interface Window {
    Stripe?: (publishableKey: string) => StripeJsInstance;
  }
}

let stripeScriptPromise: Promise<void> | null = null;

function ensureStripeJsLoaded(): Promise<void> {
  if (typeof window === 'undefined') {
    return Promise.reject(new Error('Stripe.js requires a browser environment.'));
  }
  if (typeof window.Stripe === 'function') {
    return Promise.resolve();
  }
  if (!stripeScriptPromise) {
    stripeScriptPromise = new Promise<void>((resolve, reject) => {
      const existing = document.querySelector<HTMLScriptElement>(
        'script[src="https://js.stripe.com/v3/"]',
      );
      if (existing) {
        existing.addEventListener('load', () => resolve(), { once: true });
        existing.addEventListener(
          'error',
          () => reject(new Error('Failed to load Stripe.js')),
          { once: true },
        );
        return;
      }
      const script = document.createElement('script');
      script.src = 'https://js.stripe.com/v3/';
      script.async = true;
      script.onload = () => resolve();
      script.onerror = () => reject(new Error('Failed to load Stripe.js from js.stripe.com'));
      document.head.appendChild(script);
    });
  }
  return stripeScriptPromise;
}

export interface StripePaymentFormProps {
  publishableKey: string;
  clientSecret: string;
  paymentIntentId: string;
  amountCents: number;
  currency: string;
  mode: 'live' | 'test' | 'unconfigured';
  onSuccess: (paymentIntentId: string, amountCents: number, currency: string) => void;
  onCancel: () => void;
  onError: (message: string) => void;
}

export function StripePaymentForm({
  publishableKey,
  clientSecret,
  paymentIntentId,
  amountCents,
  currency,
  mode,
  onSuccess,
  onCancel,
  onError,
}: StripePaymentFormProps) {
  const mountRef = useRef<HTMLDivElement | null>(null);
  const stripeRef = useRef<StripeJsInstance | null>(null);
  const elementsRef = useRef<StripeElementsInstance | null>(null);
  const [elementReady, setElementReady] = useState(false);
  const [isConfirming, setIsConfirming] = useState(false);
  const [inlineError, setInlineError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    let paymentElement: StripePaymentElement | null = null;

    async function mountPaymentElement() {
      try {
        await ensureStripeJsLoaded();
        if (!active || !mountRef.current || typeof window.Stripe !== 'function') {
          return;
        }
        const stripe = window.Stripe(publishableKey);
        const elements = stripe.elements({
          clientSecret,
          appearance: { theme: 'stripe' },
        });
        paymentElement = elements.create('payment');
        paymentElement.on?.('ready', () => {
          if (active) setElementReady(true);
        });
        paymentElement.mount(mountRef.current);
        stripeRef.current = stripe;
        elementsRef.current = elements;
        // Fallback ready marker if 'ready' event is not fired immediately
        setTimeout(() => {
          if (active) setElementReady(true);
        }, 500);
      } catch (err) {
        if (!active) return;
        const msg = err instanceof Error ? err.message : 'Could not load Stripe Payment Element.';
        setInlineError(msg);
        onError(msg);
      }
    }

    mountPaymentElement();

    return () => {
      active = false;
      try {
        paymentElement?.unmount();
      } catch {
        // Ignore cleanup errors
      }
    };
  }, [clientSecret, publishableKey, onError]);

  async function handleConfirmSubmit(event: React.FormEvent) {
    event.preventDefault();
    if (!stripeRef.current || !elementsRef.current || isConfirming) return;

    setIsConfirming(true);
    setInlineError(null);

    try {
      const returnUrl =
        typeof window !== 'undefined'
          ? `${window.location.origin}/?checkout=success&payment_intent=${encodeURIComponent(
              paymentIntentId,
            )}`
          : 'https://example.com/';

      const result = await stripeRef.current.confirmPayment({
        elements: elementsRef.current,
        confirmParams: { return_url: returnUrl },
        redirect: 'if_required',
      });

      if (result.error) {
        const msg = result.error.message || 'Card confirmation failed.';
        setInlineError(msg);
        onError(msg);
        return;
      }

      if (result.paymentIntent) {
        if (result.paymentIntent.status === 'succeeded' || result.paymentIntent.status === 'processing') {
          onSuccess(
            result.paymentIntent.id,
            result.paymentIntent.amount || amountCents,
            (result.paymentIntent.currency || currency).toUpperCase(),
          );
          return;
        }
        setInlineError(`Payment status: ${result.paymentIntent.status}`);
      }
    } catch (err) {
      const msg = err instanceof Error ? err.message : 'Unexpected Stripe error.';
      setInlineError(msg);
      onError(msg);
    } finally {
      setIsConfirming(false);
    }
  }

  return (
    <form className="stripe-elements-card" onSubmit={handleConfirmSubmit}>
      <div className="stripe-elements-header">
        <div>
          <strong>Stripe Payment Element</strong>
          <span className="stripe-elements-sub">
            {mode === 'live' ? 'Live Mode' : 'Test Mode'} · {paymentIntentId}
          </span>
        </div>
        <button
          type="button"
          className="secondary-btn"
          onClick={onCancel}
          disabled={isConfirming}
        >
          Cancel
        </button>
      </div>

      <div ref={mountRef} className="stripe-element-mount" />
      {!elementReady && !inlineError && (
        <p className="stripe-element-loading">Loading secure Stripe card form…</p>
      )}
      {inlineError && (
        <p className="stripe-feedback error" role="alert">
          {inlineError}
        </p>
      )}

      <div className="stripe-elements-actions">
        <button
          type="submit"
          className="stripe-checkout-btn"
          disabled={!elementReady || isConfirming}
        >
          {isConfirming
            ? 'Confirming Payment…'
            : `Confirm & Pay $${(amountCents / 100).toFixed(2)} ${currency}`}
        </button>
      </div>
    </form>
  );
}
