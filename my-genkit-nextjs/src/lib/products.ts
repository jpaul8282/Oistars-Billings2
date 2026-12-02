export type ProductCategory = 'Protein' | 'Produce' | 'Pantry' | 'Dairy';
export type DealSchedule = 'weekend' | 'weekday' | 'everyday';

export interface StoreProduct {
  id: string;
  sku: string;
  name: string;
  category: ProductCategory;
  unitPrice: number;
  regularUnitPrice?: number;
  priceLabel: string;
  unit: string;
  dealSchedule: DealSchedule;
  inStock: boolean;
}

export interface ProductPriceHistoryPoint {
  label: string;
  price: number;
  isDeal: boolean;
}

export interface ProductPriceHistory {
  fluctuates: boolean;
  isDealActiveToday: boolean;
  dealPrice: number;
  regularPrice: number;
  savingsPercent: number;
  scheduleLabel: string;
  statusLabel: string;
  summaryText: string;
  points: ProductPriceHistoryPoint[];
}

export const STORE_PRODUCTS: StoreProduct[] = [
  {
    id: 'prod-chicken-breast',
    sku: 'OB-PRO-101',
    name: 'chicken breast',
    category: 'Protein',
    unitPrice: 2.99,
    regularUnitPrice: 3.99,
    priceLabel: '$2.99/lb',
    unit: '1 lb pack',
    dealSchedule: 'weekend',
    inStock: true,
  },
  {
    id: 'prod-pasta',
    sku: 'OB-PAN-201',
    name: 'pasta',
    category: 'Pantry',
    unitPrice: 0.79,
    regularUnitPrice: 1.19,
    priceLabel: '$0.79',
    unit: '16 oz box',
    dealSchedule: 'weekend',
    inStock: true,
  },
  {
    id: 'prod-canned-tomatoes',
    sku: 'OB-PAN-202',
    name: 'canned tomatoes',
    category: 'Pantry',
    unitPrice: 0.99,
    regularUnitPrice: 1.49,
    priceLabel: '$0.99',
    unit: '28 oz can',
    dealSchedule: 'weekend',
    inStock: true,
  },
  {
    id: 'prod-garlic',
    sku: 'OB-PRD-301',
    name: 'garlic',
    category: 'Produce',
    unitPrice: 0.5,
    regularUnitPrice: 0.75,
    priceLabel: '$0.50 / head',
    unit: '1 fresh bulb',
    dealSchedule: 'weekend',
    inStock: true,
  },
  {
    id: 'prod-olive-oil',
    sku: 'OB-PAN-203',
    name: 'olive oil',
    category: 'Pantry',
    unitPrice: 6.99,
    regularUnitPrice: 8.99,
    priceLabel: '$6.99',
    unit: '500 ml bottle',
    dealSchedule: 'weekend',
    inStock: true,
  },
  {
    id: 'prod-eggs',
    sku: 'OB-DRY-401',
    name: 'eggs',
    category: 'Dairy',
    unitPrice: 3.49,
    regularUnitPrice: 4.29,
    priceLabel: '$3.49 / dozen',
    unit: '12 large eggs',
    dealSchedule: 'weekday',
    inStock: true,
  },
  {
    id: 'prod-spinach',
    sku: 'OB-PRD-302',
    name: 'spinach',
    category: 'Produce',
    unitPrice: 1.99,
    regularUnitPrice: 2.69,
    priceLabel: '$1.99',
    unit: '10 oz bag',
    dealSchedule: 'weekday',
    inStock: true,
  },
  {
    id: 'prod-parmesan',
    sku: 'OB-DRY-402',
    name: 'parmesan',
    category: 'Dairy',
    unitPrice: 4.99,
    regularUnitPrice: 6.49,
    priceLabel: '$4.99',
    unit: '8 oz wedge',
    dealSchedule: 'weekday',
    inStock: true,
  },
  {
    id: 'prod-lemons',
    sku: 'OB-PRD-303',
    name: 'lemons',
    category: 'Produce',
    unitPrice: 0.5,
    regularUnitPrice: 0.75,
    priceLabel: '$0.50 each',
    unit: '1 lemon',
    dealSchedule: 'weekday',
    inStock: true,
  },
  {
    id: 'prod-rice',
    sku: 'OB-PAN-204',
    name: 'rice',
    category: 'Pantry',
    unitPrice: 2.49,
    regularUnitPrice: 3.29,
    priceLabel: '$2.49',
    unit: '2 lb bag',
    dealSchedule: 'weekday',
    inStock: true,
  },
  {
    id: 'prod-butter',
    sku: 'OB-DRY-403',
    name: 'butter',
    category: 'Dairy',
    unitPrice: 3.99,
    regularUnitPrice: 4.99,
    priceLabel: '$3.99',
    unit: '16 oz pack',
    dealSchedule: 'weekday',
    inStock: true,
  },
  {
    id: 'prod-yellow-onions',
    sku: 'OB-PRD-304',
    name: 'yellow onions',
    category: 'Produce',
    unitPrice: 1.49,
    priceLabel: '$1.49',
    unit: '2 lb bag',
    dealSchedule: 'everyday',
    inStock: true,
  },
  {
    id: 'prod-chicken-broth',
    sku: 'OB-PAN-205',
    name: 'chicken broth',
    category: 'Pantry',
    unitPrice: 1.89,
    priceLabel: '$1.89',
    unit: '32 oz carton',
    dealSchedule: 'everyday',
    inStock: true,
  },
  {
    id: 'prod-greek-yogurt',
    sku: 'OB-DRY-404',
    name: 'plain greek yogurt',
    category: 'Dairy',
    unitPrice: 3.79,
    priceLabel: '$3.79',
    unit: '24 oz tub',
    dealSchedule: 'everyday',
    inStock: true,
  },
];

export function getCurrentDayType(date: Date = new Date()): 'weekday' | 'weekend' {
  const day = date.getDay();
  return day === 0 || day === 6 ? 'weekend' : 'weekday';
}

export function hasFluctuatingPrice(product: StoreProduct): boolean {
  return product.dealSchedule !== 'everyday';
}

export function getProductPriceHistory(
  product: StoreProduct,
  todayType: 'weekday' | 'weekend',
): ProductPriceHistory {
  const fluctuates = hasFluctuatingPrice(product);
  const dealPrice = product.unitPrice;
  const regularPrice =
    fluctuates && product.regularUnitPrice && product.regularUnitPrice > dealPrice
      ? product.regularUnitPrice
      : dealPrice;
  const isDealActiveToday = fluctuates && product.dealSchedule === todayType;
  const savingsPercent =
    regularPrice > dealPrice
      ? Math.round(((regularPrice - dealPrice) / regularPrice) * 100)
      : 0;

  if (!fluctuates) {
    return {
      fluctuates: false,
      isDealActiveToday: false,
      dealPrice,
      regularPrice,
      savingsPercent: 0,
      scheduleLabel: 'Everyday Fixed Price',
      statusLabel: 'Stable daily price',
      summaryText: `Everyday price: $${dealPrice.toFixed(2)} (no schedule fluctuation)`,
      points: [
        { label: 'Mon–Fri', price: dealPrice, isDeal: false },
        { label: 'Sat–Sun', price: dealPrice, isDeal: false },
      ],
    };
  }

  const isWeekendDeal = product.dealSchedule === 'weekend';
  const scheduleLabel = isWeekendDeal
    ? 'Weekend Deal (Sat–Sun)'
    : 'Weekday Deal (Mon–Fri)';
  const points: ProductPriceHistoryPoint[] = isWeekendDeal
    ? [
        { label: 'Mon–Fri', price: regularPrice, isDeal: false },
        { label: 'Sat–Sun', price: dealPrice, isDeal: true },
      ]
    : [
        { label: 'Mon–Fri', price: dealPrice, isDeal: true },
        { label: 'Sat–Sun', price: regularPrice, isDeal: false },
      ];

  const statusLabel = isDealActiveToday
    ? `At deal low today (-${savingsPercent}%)`
    : `Drops to $${dealPrice.toFixed(2)} on ${isWeekendDeal ? 'Sat–Sun' : 'Mon–Fri'}`;

  const summaryText = `Price history (${scheduleLabel}): $${dealPrice.toFixed(2)} on ${isWeekendDeal ? 'weekends' : 'weekdays'} vs $${regularPrice.toFixed(2)} regular (${savingsPercent}% swing)`;

  return {
    fluctuates: true,
    isDealActiveToday,
    dealPrice,
    regularPrice,
    savingsPercent,
    scheduleLabel,
    statusLabel,
    summaryText,
    points,
  };
}

export function getDealsByDayType(dayType: 'weekday' | 'weekend') {
  return STORE_PRODUCTS.filter((p) => p.dealSchedule === dayType).map((p) => ({
    name: p.name,
    price: p.priceLabel,
  }));
}
