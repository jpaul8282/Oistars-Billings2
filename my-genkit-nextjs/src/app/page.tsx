'use client';

import { useEffect, useMemo, useState } from 'react';
import { streamFlow } from '@genkit-ai/next/client';
import type { bargainChefFlow } from '@/genkit/bargainChefFlow';
import type { BargainChefInput, PartialRecipe } from '@/genkit/bargainChefFlow';
import {
  NutritionPieChart,
  type DailyNutritionGoals,
} from '@/components/NutritionPieChart';
import { StripePaymentForm } from '@/components/StripePaymentForm';
import {
  STORE_PRODUCTS,
  getCurrentDayType,
  getProductPriceHistory,
  type ProductCategory,
  type StoreProduct,
} from '@/lib/products';

type FilterTab = 'all' | 'deals' | ProductCategory;

const NUTRITION_GOALS_STORAGE_KEY = 'bargain_chef_daily_nutrition_goals';

function parseGoalInput(raw: string): number | null {
  const trimmed = raw.trim();
  if (!trimmed) return null;
  const num = Number(trimmed);
  if (!Number.isFinite(num) || num <= 0) return null;
  return Math.round(num);
}

export default function Home() {
  const [craving, setCraving] = useState('something warm with chicken');
  const [recipe, setRecipe] = useState<PartialRecipe | null>(null);
  const [isStreaming, setIsStreaming] = useState(false);
  const [isDownloadingPdf, setIsDownloadingPdf] = useState(false);
  const [shareStatus, setShareStatus] = useState<string | null>(null);

  // Shopping List (under article): keyed by ingredient index
  const [checkedIngredients, setCheckedIngredients] = useState<
    Record<number, boolean>
  >({});

  // Customer Shopping Product List state
  const [productQuery, setProductQuery] = useState('');
  const [activeFilter, setActiveFilter] = useState<FilterTab>('all');
  const [cartQuantities, setCartQuantities] = useState<Record<string, number>>(
    {},
  );
  const [cartNotice, setCartNotice] = useState<string | null>(null);
  const [customerEmail, setCustomerEmail] = useState('');
  const [isCheckingOut, setIsCheckingOut] = useState(false);
  const [stripeStatus, setStripeStatus] = useState<{
    configured: boolean;
    mode: 'live' | 'test' | 'unconfigured';
    publishableKeyConfigured: boolean;
    publishableKey: string | null;
    publishableKeyMode: 'live' | 'test' | 'unconfigured';
  } | null>(null);
  const [activePaymentIntent, setActivePaymentIntent] = useState<{
    id: string;
    clientSecret: string;
    publishableKey: string;
    amountCents: number;
    currency: string;
    mode: 'live' | 'test' | 'unconfigured';
  } | null>(null);
  const [checkoutBanner, setCheckoutBanner] = useState<{
    type: 'success' | 'error' | 'info';
    message: string;
  } | null>(null);
  const [openPriceHistoryId, setOpenPriceHistoryId] = useState<string | null>(null);
  const [goalInputs, setGoalInputs] = useState<{
    calories: string;
    protein: string;
    carbs: string;
  }>({
    calories: '',
    protein: '',
    carbs: '',
  });
  const [showPreRecipeGoals, setShowPreRecipeGoals] = useState(false);

  const todayType = useMemo(() => getCurrentDayType(), []);

  const parsedGoals: DailyNutritionGoals = useMemo(
    () => ({
      calories: parseGoalInput(goalInputs.calories),
      protein: parseGoalInput(goalInputs.protein),
      carbs: parseGoalInput(goalInputs.carbs),
    }),
    [goalInputs],
  );

  const hasAnyNutritionGoal =
    parsedGoals.calories !== null ||
    parsedGoals.protein !== null ||
    parsedGoals.carbs !== null;

  useEffect(() => {
    if (typeof window === 'undefined') return;
    try {
      const saved = window.localStorage.getItem(NUTRITION_GOALS_STORAGE_KEY);
      if (!saved) return;
      const parsed = JSON.parse(saved) as Partial<Record<'calories' | 'protein' | 'carbs', unknown>>;
      setGoalInputs({
        calories: typeof parsed.calories === 'string' ? parsed.calories : '',
        protein: typeof parsed.protein === 'string' ? parsed.protein : '',
        carbs: typeof parsed.carbs === 'string' ? parsed.carbs : '',
      });
    } catch {
      // Ignore malformed stored preferences
    }
  }, []);

  useEffect(() => {
    if (typeof window === 'undefined') return;
    try {
      window.localStorage.setItem(
        NUTRITION_GOALS_STORAGE_KEY,
        JSON.stringify(goalInputs),
      );
    } catch {
      // Ignore storage quota errors
    }
  }, [goalInputs]);

  function updateGoalInput(field: 'calories' | 'protein' | 'carbs', value: string) {
    const sanitized = value.replace(/[^0-9]/g, '');
    setGoalInputs((prev) => ({
      ...prev,
      [field]: sanitized,
    }));
  }

  function applyGoalPreset(calories: number, protein: number, carbs: number) {
    setGoalInputs({
      calories: String(calories),
      protein: String(protein),
      carbs: String(carbs),
    });
  }

  function clearNutritionGoals() {
    setGoalInputs({ calories: '', protein: '', carbs: '' });
  }

  useEffect(() => {
    if (!openPriceHistoryId) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') {
        setOpenPriceHistoryId(null);
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [openPriceHistoryId]);

  useEffect(() => {
    let active = true;
    fetch('/api/stripe/status')
      .then((res) => (res.ok ? res.json() : null))
      .then((data) => {
        if (active && data && typeof data.configured === 'boolean') {
          const envPub = process.env.NEXT_PUBLIC_STRIPE_PUBLISHABLE_KEY?.trim();
          const validEnvPub =
            envPub && envPub.startsWith('pk_') && !envPub.includes('PLACEHOLDER')
              ? envPub
              : null;
          const resolvedPub =
            typeof data.publishableKey === 'string' &&
            data.publishableKey.startsWith('pk_')
              ? data.publishableKey
              : validEnvPub;
          setStripeStatus({
            configured: data.configured,
            mode: data.mode || 'unconfigured',
            publishableKeyConfigured: Boolean(resolvedPub || data.publishableKeyConfigured),
            publishableKey: resolvedPub,
            publishableKeyMode:
              data.publishableKeyMode ||
              (resolvedPub?.startsWith('pk_live_')
                ? 'live'
                : resolvedPub
                  ? 'test'
                  : 'unconfigured'),
          });
        }
      })
      .catch(() => {
        // Non-blocking status check
      });

    if (typeof window !== 'undefined') {
      const params = new URLSearchParams(window.location.search);
      const checkoutState = params.get('checkout');
      const sessionId = params.get('session_id');

      if (checkoutState === 'success' && sessionId) {
        fetch(`/api/stripe/checkout?session_id=${encodeURIComponent(sessionId)}`)
          .then((res) => res.json().then((d) => ({ ok: res.ok, data: d })))
          .then(({ ok, data }) => {
            if (!active) return;
            if (ok && data.paymentStatus === 'paid') {
              const paidTotal =
                typeof data.amountTotalCents === 'number'
                  ? `$${(data.amountTotalCents / 100).toFixed(2)}`
                  : '';
              setCheckoutBanner({
                type: 'success',
                message: `Stripe payment confirmed (${paidTotal} ${data.currency || 'USD'}). Session ${data.sessionId}.`,
              });
              setCartQuantities({});
            } else {
              setCheckoutBanner({
                type: 'info',
                message:
                  data.error ||
                  `Stripe Checkout status: ${data.paymentStatus || data.status || 'pending'}.`,
              });
            }
          })
          .catch(() => {
            if (active) {
              setCheckoutBanner({
                type: 'info',
                message: 'Returned from Stripe Checkout.',
              });
            }
          });
      } else if (checkoutState === 'canceled') {
        setCheckoutBanner({
          type: 'info',
          message: 'Stripe Checkout was canceled. Your cart items are still saved.',
        });
      }
    }

    return () => {
      active = false;
    };
  }, []);

  async function generateRecipe(event: React.FormEvent) {
    event.preventDefault();
    if (!craving.trim()) return;
    setRecipe(null);
    setCheckedIngredients({});
    setShareStatus(null);
    setIsStreaming(true);
    try {
      const input: BargainChefInput = { craving };
      // Pass the flow's type so input, output, and stream chunks are typed.
      const result = streamFlow<typeof bargainChefFlow>({
        url: '/api/bargainChefFlow',
        input,
      });
      for await (const partial of result.stream) {
        setRecipe(partial);
      }
      await result.output;
    } catch (err) {
      console.error('Failed to generate recipe', err);
    } finally {
      setIsStreaming(false);
    }
  }

  async function shareRecipe() {
    if (!recipe) return;
    const title = recipe.title || 'Bargain Chef Recipe';
    const description =
      recipe.description ||
      "Check out this recipe built around today's grocery deals.";

    if (typeof navigator !== 'undefined' && typeof navigator.share === 'function') {
      try {
        await navigator.share({
          title,
          text: description,
          url: typeof window !== 'undefined' ? window.location.href : undefined,
        });
        setShareStatus('Shared!');
        setTimeout(() => setShareStatus(null), 2500);
        return;
      } catch (err) {
        if (err instanceof Error && err.name === 'AbortError') {
          return;
        }
        console.error('Web Share API failed, falling back to clipboard:', err);
      }
    }

    if (typeof navigator !== 'undefined' && navigator.clipboard) {
      try {
        await navigator.clipboard.writeText(`${title}\n\n${description}`);
        setShareStatus('Copied!');
        setTimeout(() => setShareStatus(null), 2500);
        return;
      } catch (err) {
        console.error('Clipboard fallback failed:', err);
      }
    }

    setShareStatus('Share unavailable');
    setTimeout(() => setShareStatus(null), 2500);
  }

  function toggleIngredientChecked(index: number) {
    setCheckedIngredients((prev) => ({
      ...prev,
      [index]: !prev[index],
    }));
  }

  function setAllIngredientsChecked(checked: boolean) {
    if (!recipe?.ingredients) return;
    if (!checked) {
      setCheckedIngredients({});
      return;
    }
    const next: Record<number, boolean> = {};
    recipe.ingredients.forEach((_, idx) => {
      next[idx] = true;
    });
    setCheckedIngredients(next);
  }

  function updateProductQuantity(productId: string, delta: number) {
    setCartQuantities((prev) => {
      const nextQty = (prev[productId] || 0) + delta;
      if (nextQty <= 0) {
        const copy = { ...prev };
        delete copy[productId];
        return copy;
      }
      return { ...prev, [productId]: nextQty };
    });
  }

  function addMatchedRecipeDealsToCart() {
    if (!recipe?.ingredients) return;
    const matchedIds = new Set<string>();
    recipe.ingredients.forEach((ing) => {
      const ingName = (ing.name || '').toLowerCase();
      if (!ingName) return;
      STORE_PRODUCTS.forEach((product) => {
        if (
          product.inStock &&
          (ingName.includes(product.name.toLowerCase()) ||
            product.name.toLowerCase().includes(ingName))
        ) {
          matchedIds.add(product.id);
        }
      });
    });

    if (matchedIds.size === 0) {
      setCartNotice('No direct store catalog matches found for this recipe.');
      setTimeout(() => setCartNotice(null), 3000);
      return;
    }

    setCartQuantities((prev) => {
      const next = { ...prev };
      matchedIds.forEach((id) => {
        next[id] = (next[id] || 0) + 1;
      });
      return next;
    });
    setCartNotice(
      `Added ${matchedIds.size} matching store ${matchedIds.size === 1 ? 'product' : 'products'} to your customer cart.`,
    );
    setTimeout(() => setCartNotice(null), 3000);
  }

  async function copyCustomerOrder() {
    if (cartItems.length === 0) return;
    const lines = [
      'Bargain Chef — Customer Shopping Order',
      ...cartItems.map(
        ({ product, qty }) =>
          `- ${qty}x ${product.name} (${product.unit}) — $${(
            product.unitPrice * qty
          ).toFixed(2)}`,
      ),
      `Estimated Total: $${cartSubtotal.toFixed(2)}`,
    ];

    if (typeof navigator !== 'undefined' && navigator.clipboard) {
      try {
        await navigator.clipboard.writeText(lines.join('\n'));
        setCartNotice('Order summary copied to clipboard.');
        setTimeout(() => setCartNotice(null), 2500);
      } catch {
        setCartNotice('Could not copy order summary.');
        setTimeout(() => setCartNotice(null), 2500);
      }
    }
  }

  async function checkoutWithStripe() {
    if (cartItems.length === 0 || isCheckingOut) return;
    setIsCheckingOut(true);
    setCheckoutBanner(null);

    try {
      const response = await fetch('/api/stripe/checkout', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          items: cartItems.map(({ product, qty }) => ({
            productId: product.id,
            quantity: qty,
          })),
          customerEmail: customerEmail.trim() || undefined,
        }),
      });

      const data = await response.json();
      if (!response.ok) {
        setCheckoutBanner({
          type: 'error',
          message: data.error || 'Unable to start Stripe Checkout.',
        });
        return;
      }

      if (data.url && typeof window !== 'undefined') {
        window.location.assign(data.url);
        return;
      }

      setCheckoutBanner({
        type: 'success',
        message: `Stripe Checkout Session ${data.sessionId} created.`,
      });
    } catch (err) {
      console.error('Stripe checkout request failed:', err);
      setCheckoutBanner({
        type: 'error',
        message: 'Network error while contacting the Stripe Checkout API.',
      });
    } finally {
      setIsCheckingOut(false);
    }
  }

  async function checkoutWithStripeElements() {
    if (cartItems.length === 0 || isCheckingOut) return;
    setIsCheckingOut(true);
    setCheckoutBanner(null);

    try {
      const response = await fetch('/api/stripe/payment-intent', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          items: cartItems.map(({ product, qty }) => ({
            productId: product.id,
            quantity: qty,
          })),
          customerEmail: customerEmail.trim() || undefined,
        }),
      });

      const data = await response.json();
      if (!response.ok) {
        setCheckoutBanner({
          type: 'error',
          message: data.error || 'Unable to initialize Stripe Payment Element.',
        });
        return;
      }

      const envPub = process.env.NEXT_PUBLIC_STRIPE_PUBLISHABLE_KEY?.trim();
      const validEnvPub =
        envPub && envPub.startsWith('pk_') && !envPub.includes('PLACEHOLDER')
          ? envPub
          : null;
      const pubKey =
        (typeof data.publishableKey === 'string' &&
        data.publishableKey.startsWith('pk_')
          ? data.publishableKey
          : null) ||
        stripeStatus?.publishableKey ||
        validEnvPub;

      if (!pubKey) {
        setCheckoutBanner({
          type: 'error',
          message:
            'NEXT_PUBLIC_STRIPE_PUBLISHABLE_KEY is not configured. Add your pk_live_... key in Secrets to render the Stripe Card Form.',
        });
        return;
      }

      setActivePaymentIntent({
        id: data.id,
        clientSecret: data.clientSecret,
        publishableKey: pubKey,
        amountCents: data.amountCents,
        currency: data.currency || 'USD',
        mode: data.mode || stripeStatus?.publishableKeyMode || 'test',
      });
    } catch (err) {
      console.error('Stripe PaymentIntent request failed:', err);
      setCheckoutBanner({
        type: 'error',
        message: 'Network error while creating Stripe PaymentIntent.',
      });
    } finally {
      setIsCheckingOut(false);
    }
  }

  async function downloadRecipePdf() {
    if (!recipe) return;
    setIsDownloadingPdf(true);
    try {
      const { jsPDF } = await import('jspdf');
      const doc = new jsPDF({
        orientation: 'portrait',
        unit: 'mm',
        format: 'a4',
      });

      const pageWidth = doc.internal.pageSize.getWidth();
      const margin = 20;
      const contentWidth = pageWidth - margin * 2;
      let y = 22;

      // Header Branding
      doc.setFont('helvetica', 'bold');
      doc.setFontSize(10);
      doc.setTextColor(37, 99, 235);
      doc.text('BARGAIN CHEF — GROCERY DEALS & RECIPES', margin, y);

      y += 8;
      // Recipe Title
      doc.setFont('helvetica', 'bold');
      doc.setFontSize(20);
      doc.setTextColor(26, 26, 26);
      const title = recipe.title || 'Custom Recipe';
      const splitTitle = doc.splitTextToSize(title, contentWidth);
      doc.text(splitTitle, margin, y);
      y += splitTitle.length * 8 + 2;

      // Divider Line
      doc.setDrawColor(229, 231, 235);
      doc.setLineWidth(0.5);
      doc.line(margin, y, pageWidth - margin, y);
      y += 6;

      // Description
      if (recipe.description) {
        doc.setFont('helvetica', 'italic');
        doc.setFontSize(11);
        doc.setTextColor(75, 85, 99);
        const splitDesc = doc.splitTextToSize(recipe.description, contentWidth);
        doc.text(splitDesc, margin, y);
        y += splitDesc.length * 5.5 + 4;
      }

      // Servings Badge / Text
      if (recipe.servings) {
        doc.setFont('helvetica', 'bold');
        doc.setFontSize(10);
        doc.setTextColor(31, 41, 55);
        doc.text(`Servings: ${recipe.servings} people`, margin, y);
        y += 7;
      }

      // Nutritional Summary Section
      if (recipe.nutritionalSummary) {
        const ns = recipe.nutritionalSummary;
        doc.setFont('helvetica', 'bold');
        doc.setFontSize(11);
        doc.setTextColor(17, 24, 39);
        doc.text('NUTRITIONAL SUMMARY (PER SERVING)', margin, y);
        y += 5.5;

        doc.setFont('helvetica', 'normal');
        doc.setFontSize(10);
        doc.setTextColor(55, 65, 81);
        const macroLine = [
          ns.calories !== undefined
            ? `Calories: ${Math.round(ns.calories)} kcal`
            : null,
          ns.protein !== undefined
            ? `Protein: ${Math.round(ns.protein)} g`
            : null,
          ns.carbs !== undefined ? `Carbs: ${Math.round(ns.carbs)} g` : null,
        ]
          .filter(Boolean)
          .join('   |   ');
        if (macroLine) {
          doc.text(macroLine, margin, y);
          y += 8;
        }
      }

      // Ingredients Section
      if (recipe.ingredients && recipe.ingredients.length > 0) {
        doc.setFont('helvetica', 'bold');
        doc.setFontSize(12);
        doc.setTextColor(17, 24, 39);
        doc.text('INGREDIENTS', margin, y);
        y += 6;

        doc.setFont('helvetica', 'normal');
        doc.setFontSize(10.5);

        recipe.ingredients.forEach((ing) => {
          if (y > 270) {
            doc.addPage();
            y = 20;
          }
          const bullet = '• ';
          const ingText = `${ing.quantity || ''} ${ing.name || ''}`.trim();
          doc.setTextColor(55, 65, 81);
          doc.text(bullet + ingText, margin + 2, y);

          if (ing.onSale) {
            const textWidth = doc.getTextWidth(bullet + ingText);
            doc.setFont('helvetica', 'bold');
            doc.setTextColor(46, 125, 50);
            doc.text('  [ON SALE DEAL]', margin + 2 + textWidth, y);
            doc.setFont('helvetica', 'normal');
          }
          y += 5.5;
        });

        y += 4;
      }

      // Steps Section
      if (recipe.steps && recipe.steps.length > 0) {
        if (y > 250) {
          doc.addPage();
          y = 20;
        }

        doc.setFont('helvetica', 'bold');
        doc.setFontSize(12);
        doc.setTextColor(17, 24, 39);
        doc.text('PREPARATION STEPS', margin, y);
        y += 7;

        recipe.steps.forEach((step, idx) => {
          const stepNum = `${idx + 1}. `;
          const stepLines = doc.splitTextToSize(
            stepNum + step,
            contentWidth - 4,
          );

          if (y + stepLines.length * 5.5 > 280) {
            doc.addPage();
            y = 20;
          }

          doc.setFont('helvetica', 'normal');
          doc.setFontSize(10);
          doc.setTextColor(55, 65, 81);
          doc.text(stepLines, margin + 2, y);
          y += stepLines.length * 5.2 + 3.5;
        });
      }

      // Footer
      const totalPages = doc.getNumberOfPages();
      for (let i = 1; i <= totalPages; i++) {
        doc.setPage(i);
        doc.setFont('helvetica', 'normal');
        doc.setFontSize(8.5);
        doc.setTextColor(156, 163, 175);
        doc.text(
          `Generated with Bargain Chef | Page ${i} of ${totalPages}`,
          margin,
          doc.internal.pageSize.getHeight() - 10,
        );
      }

      const fileName = `${(recipe.title || 'recipe').toLowerCase().replace(/[^a-z0-9]+/g, '_')}.pdf`;
      doc.save(fileName);
    } catch (err) {
      console.error('Error generating PDF with jspdf:', err);
    } finally {
      setIsDownloadingPdf(false);
    }
  }

  const ingredientCount = recipe?.ingredients?.length || 0;
  const checkedCount = recipe?.ingredients
    ? recipe.ingredients.filter((_, idx) => Boolean(checkedIngredients[idx])).length
    : 0;

  const filteredProducts = useMemo(() => {
    const q = productQuery.trim().toLowerCase();
    return STORE_PRODUCTS.filter((product) => {
      if (activeFilter === 'deals' && product.dealSchedule !== todayType) {
        return false;
      }
      if (
        activeFilter !== 'all' &&
        activeFilter !== 'deals' &&
        product.category !== activeFilter
      ) {
        return false;
      }
      if (q) {
        return (
          product.name.toLowerCase().includes(q) ||
          product.category.toLowerCase().includes(q) ||
          product.sku.toLowerCase().includes(q)
        );
      }
      return true;
    });
  }, [activeFilter, productQuery, todayType]);

  const cartItems = useMemo(() => {
    return Object.entries(cartQuantities)
      .map(([id, qty]) => {
        const product = STORE_PRODUCTS.find((p) => p.id === id);
        return product ? { product, qty } : null;
      })
      .filter((item): item is { product: StoreProduct; qty: number } =>
        Boolean(item),
      );
  }, [cartQuantities]);

  const cartTotalCount = cartItems.reduce((sum, item) => sum + item.qty, 0);
  const cartSubtotal = cartItems.reduce(
    (sum, item) => sum + item.product.unitPrice * item.qty,
    0,
  );
  const loyaltyRewardGoal = 250;
  const loyaltyPointsEarned = Math.max(0, Math.round(cartSubtotal * 10));
  const loyaltyProgressPct = Math.min(
    100,
    Math.round((loyaltyPointsEarned / loyaltyRewardGoal) * 100),
  );
  const loyaltyPointsRemaining = Math.max(
    0,
    loyaltyRewardGoal - loyaltyPointsEarned,
  );

  return (
    <main>
      <h1>Bargain Chef</h1>
      <p className="tagline">
        Tell me what you feel like eating and I&apos;ll suggest a recipe built
        around today&apos;s grocery deals.
      </p>

      <form className="prompt" onSubmit={generateRecipe}>
        <input
          type="text"
          value={craving}
          onChange={(e) => setCraving(e.target.value)}
          name="craving"
          placeholder="What are you in the mood for?"
          disabled={isStreaming}
        />
        <button type="submit" disabled={isStreaming}>
          {isStreaming ? 'Cooking…' : 'Suggest a recipe'}
        </button>
      </form>

      {!recipe && (
        <div className="pre-goals-bar">
          <div className="pre-goals-top">
            <span className="pre-goals-summary">
              {hasAnyNutritionGoal
                ? `Daily goals: ${[
                    parsedGoals.calories !== null ? `${parsedGoals.calories} kcal` : null,
                    parsedGoals.protein !== null ? `${parsedGoals.protein}g protein` : null,
                    parsedGoals.carbs !== null ? `${parsedGoals.carbs}g carbs` : null,
                  ]
                    .filter(Boolean)
                    .join(' · ')}`
                : 'Optional: Set daily calorie or macro goals to compare recipes against.'}
            </span>
            <button
              type="button"
              className="secondary-btn"
              onClick={() => setShowPreRecipeGoals((prev) => !prev)}
            >
              {showPreRecipeGoals ? 'Hide goals' : 'Set daily goals'}
            </button>
          </div>
          {showPreRecipeGoals && (
            <div className="nutrition-goals-panel">
              <div className="nutrition-goals-inputs">
                <label className="goal-field">
                  <span>Daily Calories (kcal)</span>
                  <input
                    type="number"
                    inputMode="numeric"
                    min="0"
                    placeholder="e.g. 2000"
                    value={goalInputs.calories}
                    onChange={(e) => updateGoalInput('calories', e.target.value)}
                  />
                </label>
                <label className="goal-field">
                  <span>Protein Goal (g)</span>
                  <input
                    type="number"
                    inputMode="numeric"
                    min="0"
                    placeholder="e.g. 120"
                    value={goalInputs.protein}
                    onChange={(e) => updateGoalInput('protein', e.target.value)}
                  />
                </label>
                <label className="goal-field">
                  <span>Carbs Goal (g)</span>
                  <input
                    type="number"
                    inputMode="numeric"
                    min="0"
                    placeholder="e.g. 220"
                    value={goalInputs.carbs}
                    onChange={(e) => updateGoalInput('carbs', e.target.value)}
                  />
                </label>
              </div>
              <div className="nutrition-goals-presets">
                <button
                  type="button"
                  className="preset-chip"
                  onClick={() => applyGoalPreset(2000, 120, 225)}
                >
                  2,000 kcal Balanced
                </button>
                <button
                  type="button"
                  className="preset-chip"
                  onClick={() => applyGoalPreset(1800, 150, 160)}
                >
                  1,800 kcal High-Protein
                </button>
                {hasAnyNutritionGoal && (
                  <button
                    type="button"
                    className="preset-chip preset-chip-clear"
                    onClick={clearNutritionGoals}
                  >
                    Clear goals
                  </button>
                )}
              </div>
            </div>
          )}
        </div>
      )}

      {recipe && (
        <>
          <article>
            <div className="article-header">
              <div>
                {recipe.title && <h2>{recipe.title}</h2>}
                {recipe.servings && (
                  <p className="serves">
                    <strong>Serves:</strong> {recipe.servings}
                  </p>
                )}
              </div>

              <div className="article-actions">
                <button
                  type="button"
                  className="share-btn"
                  onClick={shareRecipe}
                  title="Share recipe title and description"
                >
                  <svg
                    width="16"
                    height="16"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    aria-hidden="true"
                  >
                    <circle cx="18" cy="5" r="3" />
                    <circle cx="6" cy="12" r="3" />
                    <circle cx="18" cy="19" r="3" />
                    <line x1="8.59" y1="13.51" x2="15.42" y2="17.49" />
                    <line x1="15.41" y1="6.51" x2="8.59" y2="10.49" />
                  </svg>
                  <span>{shareStatus || 'Share'}</span>
                </button>

                <button
                  type="button"
                  className="download-btn"
                  onClick={downloadRecipePdf}
                  disabled={isDownloadingPdf}
                  title="Download Recipe as PDF"
                >
                  <svg
                    width="16"
                    height="16"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    aria-hidden="true"
                  >
                    <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
                    <polyline points="7 10 12 15 17 10" />
                    <line x1="12" y1="15" x2="12" y2="3" />
                  </svg>
                  <span>
                    {isDownloadingPdf ? 'Generating PDF…' : 'Download Recipe'}
                  </span>
                </button>
              </div>
            </div>

            {recipe.description && (
              <p className="description">{recipe.description}</p>
            )}

            {recipe.nutritionalSummary && (
              <section
                className="nutrition-section"
                aria-label="Nutritional Summary"
              >
                <div className="nutrition-header-row">
                  <h3>Nutritional Summary (Estimated per serving)</h3>
                  {hasAnyNutritionGoal && (
                    <span className="nutrition-goal-active-badge">
                      Comparing vs. daily goal
                    </span>
                  )}
                </div>

                <div className="nutrition-goals-panel">
                  <div className="nutrition-goals-inputs">
                    <label className="goal-field">
                      <span>Daily Calories (kcal)</span>
                      <input
                        type="number"
                        inputMode="numeric"
                        min="0"
                        placeholder="e.g. 2000"
                        value={goalInputs.calories}
                        onChange={(e) =>
                          updateGoalInput('calories', e.target.value)
                        }
                      />
                    </label>
                    <label className="goal-field">
                      <span>Protein Goal (g)</span>
                      <input
                        type="number"
                        inputMode="numeric"
                        min="0"
                        placeholder="e.g. 120"
                        value={goalInputs.protein}
                        onChange={(e) =>
                          updateGoalInput('protein', e.target.value)
                        }
                      />
                    </label>
                    <label className="goal-field">
                      <span>Carbs Goal (g)</span>
                      <input
                        type="number"
                        inputMode="numeric"
                        min="0"
                        placeholder="e.g. 220"
                        value={goalInputs.carbs}
                        onChange={(e) =>
                          updateGoalInput('carbs', e.target.value)
                        }
                      />
                    </label>
                  </div>
                  <div className="nutrition-goals-presets">
                    <span className="presets-label">Quick goals:</span>
                    <button
                      type="button"
                      className="preset-chip"
                      onClick={() => applyGoalPreset(2000, 120, 225)}
                    >
                      2,000 kcal Balanced
                    </button>
                    <button
                      type="button"
                      className="preset-chip"
                      onClick={() => applyGoalPreset(1800, 150, 160)}
                    >
                      1,800 kcal High-Protein
                    </button>
                    {hasAnyNutritionGoal && (
                      <button
                        type="button"
                        className="preset-chip preset-chip-clear"
                        onClick={clearNutritionGoals}
                      >
                        Clear
                      </button>
                    )}
                  </div>
                </div>

                <div className="nutrition-layout">
                  <NutritionPieChart
                    summary={recipe.nutritionalSummary}
                    goals={parsedGoals}
                    isStreaming={isStreaming}
                  />
                  <div className="nutrition-grid">
                    {(() => {
                      const calActual =
                        recipe.nutritionalSummary.calories !== undefined
                          ? Math.max(0, Math.round(recipe.nutritionalSummary.calories))
                          : null;
                      const calGoal = parsedGoals.calories;
                      const calPct =
                        calActual !== null && calGoal !== null
                          ? Math.round((calActual / calGoal) * 100)
                          : null;
                      const calOver =
                        calActual !== null && calGoal !== null && calActual > calGoal;
                      return (
                        <div className="nutrition-stat nutrition-stat-calories">
                          <span className="nutrition-stat-header">
                            <span
                              className="nutrition-dot"
                              style={{ backgroundColor: '#2563eb' }}
                            />
                            <span className="nutrition-label">Calories (kcal)</span>
                          </span>
                          <span className="nutrition-value">
                            {calActual !== null ? `${calActual}` : '—'}
                          </span>
                          {calGoal !== null && calActual !== null && calPct !== null && (
                            <div className="nutrition-goal-meta">
                              <span
                                className={`nutrition-goal-text ${calOver ? 'over' : ''}`}
                              >
                                {calPct}% of {calGoal.toLocaleString()} kcal
                              </span>
                              <div className="nutrition-goal-bar" aria-hidden="true">
                                <div
                                  className={`nutrition-goal-bar-fill ${calOver ? 'over' : ''}`}
                                  style={{
                                    width: `${Math.min(100, calPct)}%`,
                                    backgroundColor: calOver ? '#dc2626' : '#2563eb',
                                  }}
                                />
                              </div>
                            </div>
                          )}
                        </div>
                      );
                    })()}

                    {(() => {
                      const protActual =
                        recipe.nutritionalSummary.protein !== undefined
                          ? Math.max(0, Math.round(recipe.nutritionalSummary.protein))
                          : null;
                      const protGoal = parsedGoals.protein;
                      const protPct =
                        protActual !== null && protGoal !== null
                          ? Math.round((protActual / protGoal) * 100)
                          : null;
                      const protOver =
                        protActual !== null &&
                        protGoal !== null &&
                        protActual > protGoal;
                      return (
                        <div className="nutrition-stat nutrition-stat-protein">
                          <span className="nutrition-stat-header">
                            <span
                              className="nutrition-dot"
                              style={{ backgroundColor: '#16a34a' }}
                            />
                            <span className="nutrition-label">Protein</span>
                          </span>
                          <span className="nutrition-value">
                            {protActual !== null ? `${protActual}g` : '—'}
                          </span>
                          {protGoal !== null &&
                            protActual !== null &&
                            protPct !== null && (
                              <div className="nutrition-goal-meta">
                                <span
                                  className={`nutrition-goal-text ${protOver ? 'over' : ''}`}
                                >
                                  {protPct}% of {protGoal}g goal
                                </span>
                                <div className="nutrition-goal-bar" aria-hidden="true">
                                  <div
                                    className={`nutrition-goal-bar-fill ${protOver ? 'over' : ''}`}
                                    style={{
                                      width: `${Math.min(100, protPct)}%`,
                                      backgroundColor: protOver ? '#dc2626' : '#16a34a',
                                    }}
                                  />
                                </div>
                              </div>
                            )}
                        </div>
                      );
                    })()}

                    {(() => {
                      const carbActual =
                        recipe.nutritionalSummary.carbs !== undefined
                          ? Math.max(0, Math.round(recipe.nutritionalSummary.carbs))
                          : null;
                      const carbGoal = parsedGoals.carbs;
                      const carbPct =
                        carbActual !== null && carbGoal !== null
                          ? Math.round((carbActual / carbGoal) * 100)
                          : null;
                      const carbOver =
                        carbActual !== null &&
                        carbGoal !== null &&
                        carbActual > carbGoal;
                      return (
                        <div className="nutrition-stat nutrition-stat-carbs">
                          <span className="nutrition-stat-header">
                            <span
                              className="nutrition-dot"
                              style={{ backgroundColor: '#f59e0b' }}
                            />
                            <span className="nutrition-label">Carbs</span>
                          </span>
                          <span className="nutrition-value">
                            {carbActual !== null ? `${carbActual}g` : '—'}
                          </span>
                          {carbGoal !== null &&
                            carbActual !== null &&
                            carbPct !== null && (
                              <div className="nutrition-goal-meta">
                                <span
                                  className={`nutrition-goal-text ${carbOver ? 'over' : ''}`}
                                >
                                  {carbPct}% of {carbGoal}g goal
                                </span>
                                <div className="nutrition-goal-bar" aria-hidden="true">
                                  <div
                                    className={`nutrition-goal-bar-fill ${carbOver ? 'over' : ''}`}
                                    style={{
                                      width: `${Math.min(100, carbPct)}%`,
                                      backgroundColor: carbOver ? '#dc2626' : '#f59e0b',
                                    }}
                                  />
                                </div>
                              </div>
                            )}
                        </div>
                      );
                    })()}
                  </div>
                </div>
              </section>
            )}

            {recipe.ingredients && recipe.ingredients.length > 0 && (
              <>
                <h3>Ingredients</h3>
                <ul className="ingredients">
                  {recipe.ingredients.map((ing, i) => (
                    <li key={i}>
                      {ing.quantity} {ing.name}
                      {ing.onSale && <span className="badge">on sale</span>}
                    </li>
                  ))}
                </ul>
              </>
            )}

            {recipe.steps && recipe.steps.length > 0 && (
              <>
                <h3>Steps</h3>
                <ol className="steps">
                  {recipe.steps.map((step, i) => (
                    <li key={i}>{step}</li>
                  ))}
                </ol>
              </>
            )}
          </article>

          {recipe.ingredients && recipe.ingredients.length > 0 && (
            <section
              className="shopping-list-section"
              aria-label="Shopping List"
            >
              <div className="section-header-row">
                <div>
                  <h2>Shopping List</h2>
                  <p className="section-subtitle">
                    {checkedCount} of {ingredientCount} items checked off
                  </p>
                </div>
                <div className="shopping-list-controls">
                  {checkedCount < ingredientCount ? (
                    <button
                      type="button"
                      className="secondary-btn"
                      onClick={() => setAllIngredientsChecked(true)}
                    >
                      Check all
                    </button>
                  ) : (
                    <button
                      type="button"
                      className="secondary-btn"
                      onClick={() => setAllIngredientsChecked(false)}
                    >
                      Uncheck all
                    </button>
                  )}
                  <button
                    type="button"
                    className="secondary-btn accent"
                    onClick={addMatchedRecipeDealsToCart}
                  >
                    + Add matched deals to cart
                  </button>
                </div>
              </div>

              <ul className="shopping-checklist">
                {recipe.ingredients.map((ing, idx) => {
                  const isChecked = Boolean(checkedIngredients[idx]);
                  const labelText = `${ing.quantity || ''} ${ing.name || ''}`.trim();
                  return (
                    <li
                      key={`${idx}-${ing.name || 'item'}`}
                      className={`checklist-item ${isChecked ? 'checked' : ''}`}
                    >
                      <label className="checklist-label">
                        <input
                          type="checkbox"
                          checked={isChecked}
                          onChange={() => toggleIngredientChecked(idx)}
                        />
                        <span className="checklist-text">
                          {labelText || 'Ingredient'}
                        </span>
                        {ing.onSale && <span className="badge">on sale</span>}
                      </label>
                    </li>
                  );
                })}
              </ul>
            </section>
          )}
        </>
      )}

      <section
        className="product-catalog-section"
        aria-label="Shopping Product List"
      >
        <div className="section-header-row">
          <div>
            <h2>Customer Shopping Product List</h2>
            <p className="section-subtitle">
              Browse in-stock store items and today&apos;s{' '}
              <strong>
                {todayType === 'weekend' ? 'Weekend' : 'Weekday'} Deals
              </strong>
              .
            </p>
          </div>
          <div className="catalog-header-badges">
            {stripeStatus && (
              <span
                className={`stripe-status-badge ${
                  stripeStatus.configured && stripeStatus.publishableKeyConfigured
                    ? 'ready'
                    : 'setup'
                }`}
              >
                {stripeStatus.configured && stripeStatus.publishableKeyConfigured
                  ? stripeStatus.mode === 'live' || stripeStatus.publishableKeyMode === 'live'
                    ? 'Stripe Live Ready'
                    : 'Stripe Test Ready'
                  : stripeStatus.publishableKeyConfigured
                    ? 'Publishable Key Ready (Secret Needed)'
                    : 'Stripe Key Needed'}
              </span>
            )}
            <span className="cart-pill">
              Cart: {cartTotalCount} {cartTotalCount === 1 ? 'item' : 'items'} · $
              {cartSubtotal.toFixed(2)}
            </span>
          </div>
        </div>

        {cartNotice && (
          <p className="cart-notice" role="status">
            {cartNotice}
          </p>
        )}

        {checkoutBanner && (
          <p
            className={`stripe-feedback ${checkoutBanner.type}`}
            role="status"
          >
            {checkoutBanner.message}
          </p>
        )}

        <div className="catalog-toolbar">
          <input
            type="search"
            className="catalog-search"
            value={productQuery}
            onChange={(e) => setProductQuery(e.target.value)}
            placeholder="Search groceries (e.g. chicken, pasta, spinach)…"
            aria-label="Search customer products"
          />

          <div className="filter-pills" role="tablist" aria-label="Product filters">
            {(
              [
                ['all', 'All Products'],
                ['deals', "Today's Deals"],
                ['Protein', 'Protein'],
                ['Produce', 'Produce'],
                ['Pantry', 'Pantry'],
                ['Dairy', 'Dairy'],
              ] as [FilterTab, string][]
            ).map(([tabKey, tabLabel]) => (
              <button
                key={tabKey}
                type="button"
                role="tab"
                aria-selected={activeFilter === tabKey}
                className={`filter-pill ${activeFilter === tabKey ? 'active' : ''}`}
                onClick={() => setActiveFilter(tabKey)}
              >
                {tabLabel}
              </button>
            ))}
          </div>
        </div>

        {filteredProducts.length === 0 ? (
          <p className="empty-catalog">
            No store products match your filter.
          </p>
        ) : (
          <div className="product-grid">
            {filteredProducts.map((product) => {
              const qty = cartQuantities[product.id] || 0;
              const isOnSaleToday = product.dealSchedule === todayType;
              const priceHistory = getProductPriceHistory(product, todayType);
              const isTooltipOpen = openPriceHistoryId === product.id;
              const tooltipId = `price-history-tooltip-${product.id}`;

              return (
                <div key={product.id} className="product-card">
                  <div className="product-card-top">
                    <span className="product-category">{product.category}</span>
                    {isOnSaleToday && (
                      <span className="badge deal-badge">Today&apos;s Deal</span>
                    )}
                  </div>
                  <h3 className="product-name">{product.name}</h3>
                  <p className="product-meta">
                    {product.unit} · {product.sku}
                  </p>
                  <div className="product-card-footer">
                    <div className="product-price-group">
                      <span className="product-price">{product.priceLabel}</span>
                      {priceHistory.fluctuates && (
                        <div
                          className={`price-history-trigger ${isTooltipOpen ? 'open' : ''}`}
                          onMouseLeave={() => {
                            if (isTooltipOpen) setOpenPriceHistoryId(null);
                          }}
                        >
                          <button
                            type="button"
                            className={`price-history-btn ${
                              priceHistory.isDealActiveToday ? 'deal-low' : 'fluctuating'
                            }`}
                            title={priceHistory.summaryText}
                            aria-label={`Price history for ${product.name}: ${priceHistory.summaryText}`}
                            aria-expanded={isTooltipOpen}
                            aria-describedby={tooltipId}
                            onClick={() =>
                              setOpenPriceHistoryId((prev) =>
                                prev === product.id ? null : product.id,
                              )
                            }
                          >
                            <svg
                              width="14"
                              height="14"
                              viewBox="0 0 24 24"
                              fill="none"
                              stroke="currentColor"
                              strokeWidth="2.2"
                              strokeLinecap="round"
                              strokeLinejoin="round"
                              aria-hidden="true"
                            >
                              {priceHistory.isDealActiveToday ? (
                                <>
                                  <polyline points="22 17 13.5 8.5 8.5 13.5 2 7" />
                                  <polyline points="16 17 22 17 22 11" />
                                </>
                              ) : (
                                <>
                                  <polyline points="22 7 13.5 15.5 8.5 10.5 2 17" />
                                  <polyline points="16 7 22 7 22 13" />
                                </>
                              )}
                            </svg>
                          </button>

                          <div
                            id={tooltipId}
                            role="tooltip"
                            className="price-history-tooltip"
                          >
                            <div className="price-history-tooltip-header">
                              <span className="price-history-tooltip-title">
                                Price History
                              </span>
                              <span className="price-history-swing-pill">
                                -{priceHistory.savingsPercent}% deal
                              </span>
                            </div>
                            <div className="price-history-schedule-label">
                              {priceHistory.scheduleLabel}
                            </div>
                            <svg
                              className="price-history-sparkline"
                              viewBox="0 0 120 32"
                              aria-hidden="true"
                            >
                              {(() => {
                                const [first, second] = priceHistory.points;
                                const y1 = first.isDeal ? 24 : 8;
                                const y2 = second.isDeal ? 24 : 8;
                                return (
                                  <>
                                    <line
                                      x1="12"
                                      y1="24"
                                      x2="108"
                                      y2="24"
                                      stroke="#e2e8f0"
                                      strokeWidth="1"
                                      strokeDasharray="2 2"
                                    />
                                    <polyline
                                      fill="none"
                                      stroke={
                                        priceHistory.isDealActiveToday
                                          ? '#15803d'
                                          : '#b45309'
                                      }
                                      strokeWidth="2.2"
                                      strokeLinecap="round"
                                      strokeLinejoin="round"
                                      points={`16,${y1} 54,${y1} 66,${y2} 104,${y2}`}
                                    />
                                    <circle
                                      cx="16"
                                      cy={y1}
                                      r="3.2"
                                      fill={first.isDeal ? '#15803d' : '#64748b'}
                                    />
                                    <circle
                                      cx="104"
                                      cy={y2}
                                      r="3.2"
                                      fill={second.isDeal ? '#15803d' : '#64748b'}
                                    />
                                  </>
                                );
                              })()}
                            </svg>
                            <div className="price-history-points">
                              {priceHistory.points.map((pt) => {
                                const isCurrentTier =
                                  (todayType === 'weekday' && pt.label === 'Mon–Fri') ||
                                  (todayType === 'weekend' && pt.label === 'Sat–Sun');
                                return (
                                  <div
                                    key={pt.label}
                                    className={`price-history-point ${
                                      pt.isDeal ? 'is-deal' : ''
                                    } ${isCurrentTier ? 'is-today' : ''}`}
                                  >
                                    <span>
                                      {pt.label}
                                      {isCurrentTier ? ' (Today)' : ''}
                                    </span>
                                    <strong>${pt.price.toFixed(2)}</strong>
                                  </div>
                                );
                              })}
                            </div>
                            <div className="price-history-status">
                              {priceHistory.statusLabel}
                            </div>
                          </div>
                        </div>
                      )}
                    </div>
                    {qty === 0 ? (
                      <button
                        type="button"
                        className="add-cart-btn"
                        onClick={() => updateProductQuantity(product.id, 1)}
                      >
                        Add to Cart
                      </button>
                    ) : (
                      <div className="qty-stepper" aria-label={`Quantity for ${product.name}`}>
                        <button
                          type="button"
                          onClick={() => updateProductQuantity(product.id, -1)}
                          aria-label={`Decrease ${product.name}`}
                        >
                          −
                        </button>
                        <span>{qty}</span>
                        <button
                          type="button"
                          onClick={() => updateProductQuantity(product.id, 1)}
                          aria-label={`Increase ${product.name}`}
                        >
                          +
                        </button>
                      </div>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )}

        {cartItems.length > 0 && (
          <div className="customer-cart-summary">
            <div className="section-header-row">
              <h3>Your Customer Cart ({cartTotalCount})</h3>
              <div className="shopping-list-controls">
                <button
                  type="button"
                  className="secondary-btn"
                  onClick={copyCustomerOrder}
                >
                  Copy Order
                </button>
                <button
                  type="button"
                  className="secondary-btn"
                  onClick={() => setCartQuantities({})}
                >
                  Clear Cart
                </button>
              </div>
            </div>
            <ul className="cart-items-list">
              {cartItems.map(({ product, qty }) => (
                <li key={product.id} className="cart-item-row">
                  <span>
                    {qty}× <strong>{product.name}</strong> ({product.unit})
                  </span>
                  <span>${(product.unitPrice * qty).toFixed(2)}</span>
                </li>
              ))}
            </ul>
            <div className="cart-total-row">
              <span>Estimated Subtotal</span>
              <strong>${cartSubtotal.toFixed(2)}</strong>
            </div>
            <div
              className="cart-loyalty-tracker"
              aria-label="Loyalty points tracker"
            >
              <div className="cart-loyalty-header">
                <span className="cart-loyalty-title">
                  Loyalty Points Tracker
                </span>
                <span className="cart-loyalty-badge">
                  +{loyaltyPointsEarned.toLocaleString()} pts
                </span>
              </div>
              <div className="cart-loyalty-progress-track" aria-hidden="true">
                <div
                  className="cart-loyalty-progress-fill"
                  style={{ width: `${loyaltyProgressPct}%` }}
                />
              </div>
              <div className="cart-loyalty-meta">
                <span>10 pts per $1 subtotal</span>
                <span>
                  {loyaltyPointsRemaining === 0
                    ? `${loyaltyRewardGoal}+ pts reached — $5 reward unlocked!`
                    : `${loyaltyPointsRemaining} pts to $5 reward (${loyaltyProgressPct}%)`}
                </span>
              </div>
            </div>
            <div className="stripe-checkout-bar">
              <input
                type="email"
                className="stripe-email-input"
                value={customerEmail}
                onChange={(e) => setCustomerEmail(e.target.value)}
                placeholder="Receipt email (optional)"
                aria-label="Customer receipt email"
                disabled={isCheckingOut}
              />
              <button
                type="button"
                className="stripe-checkout-btn"
                onClick={checkoutWithStripeElements}
                disabled={isCheckingOut}
              >
                {isCheckingOut
                  ? 'Connecting to Stripe…'
                  : `Pay $${cartSubtotal.toFixed(2)} by Card (Stripe)`}
              </button>
              <button
                type="button"
                className="stripe-hosted-btn"
                onClick={checkoutWithStripe}
                disabled={isCheckingOut}
              >
                Hosted Checkout
              </button>
            </div>

            {activePaymentIntent && (
              <StripePaymentForm
                publishableKey={activePaymentIntent.publishableKey}
                clientSecret={activePaymentIntent.clientSecret}
                paymentIntentId={activePaymentIntent.id}
                amountCents={activePaymentIntent.amountCents}
                currency={activePaymentIntent.currency}
                mode={activePaymentIntent.mode}
                onSuccess={(piId, paidCents, curr) => {
                  setActivePaymentIntent(null);
                  setCartQuantities({});
                  setCheckoutBanner({
                    type: 'success',
                    message: `Stripe card payment succeeded ($${(paidCents / 100).toFixed(2)} ${curr}). Intent ${piId}.`,
                  });
                }}
                onCancel={() => {
                  setActivePaymentIntent(null);
                  setCheckoutBanner({
                    type: 'info',
                    message: 'Card payment canceled. Your cart items are still saved.',
                  });
                }}
                onError={(msg) => {
                  setCheckoutBanner({
                    type: 'error',
                    message: msg,
                  });
                }}
              />
            )}
          </div>
        )}
      </section>
    </main>
  );
}
