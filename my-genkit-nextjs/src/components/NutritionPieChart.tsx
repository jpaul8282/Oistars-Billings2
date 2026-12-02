'use client';

import { Cell, Pie, PieChart, ResponsiveContainer, Tooltip } from 'recharts';
import type { NutritionalSummary } from '@/genkit/bargainChefFlow';

export interface DailyNutritionGoals {
  calories: number | null;
  protein: number | null;
  carbs: number | null;
}

interface ChartSlice {
  name: string;
  ringLabel: string;
  value: number;
  displayValue: string;
  comparisonNote?: string;
  color: string;
  sharePct: number;
}

interface NutritionPieChartProps {
  summary: Partial<NutritionalSummary>;
  goals?: DailyNutritionGoals;
  isStreaming?: boolean;
}

const COLORS = {
  calories: '#2563eb',
  protein: '#16a34a',
  carbs: '#f59e0b',
  goalTrack: '#e2e8f0',
  goalOver: '#dc2626',
  goalMet: '#0ea5e9',
};

function normalizeGoal(value: number | null | undefined): number | null {
  if (typeof value !== 'number' || !Number.isFinite(value) || value <= 0) {
    return null;
  }
  return Math.round(value);
}

function CustomTooltip({
  active,
  payload,
}: {
  active?: boolean;
  payload?: Array<{ payload?: ChartSlice }>;
}) {
  if (!active || !payload || payload.length === 0 || !payload[0]?.payload) {
    return null;
  }
  const item = payload[0].payload;
  return (
    <div className="nutrition-tooltip">
      <div className="nutrition-tooltip-ring">{item.ringLabel}</div>
      <div className="nutrition-tooltip-title">
        <span
          className="nutrition-dot"
          style={{ backgroundColor: item.color }}
        />
        <strong>{item.name}</strong>
      </div>
      <div className="nutrition-tooltip-meta">
        {item.displayValue} ({item.sharePct}%)
      </div>
      {item.comparisonNote && (
        <div className="nutrition-tooltip-goal">{item.comparisonNote}</div>
      )}
    </div>
  );
}

export function NutritionPieChart({
  summary,
  goals,
  isStreaming = false,
}: NutritionPieChartProps) {
  const calories = Math.max(0, Math.round(summary.calories ?? 0));
  const proteinGrams = Math.max(0, Math.round(summary.protein ?? 0));
  const carbsGrams = Math.max(0, Math.round(summary.carbs ?? 0));

  const calorieGoal = normalizeGoal(goals?.calories);
  const proteinGoal = normalizeGoal(goals?.protein);
  const carbsGoal = normalizeGoal(goals?.carbs);

  const hasAnyGoal =
    calorieGoal !== null || proteinGoal !== null || carbsGoal !== null;

  const proteinKcal = proteinGrams * 4;
  const carbsKcal = carbsGrams * 4;
  const remainingCalories = Math.max(0, calories - proteinKcal - carbsKcal);

  const rawMacroSlices: Omit<ChartSlice, 'sharePct'>[] = [];

  if (proteinGrams > 0) {
    rawMacroSlices.push({
      name: 'Protein',
      ringLabel: 'Recipe Macros',
      value: proteinKcal,
      displayValue: `${proteinGrams}g (${proteinKcal} kcal)`,
      comparisonNote:
        proteinGoal !== null
          ? `${Math.round((proteinGrams / proteinGoal) * 100)}% of ${proteinGoal}g daily goal`
          : undefined,
      color: COLORS.protein,
    });
  }

  if (carbsGrams > 0) {
    rawMacroSlices.push({
      name: 'Carbs',
      ringLabel: 'Recipe Macros',
      value: carbsKcal,
      displayValue: `${carbsGrams}g (${carbsKcal} kcal)`,
      comparisonNote:
        carbsGoal !== null
          ? `${Math.round((carbsGrams / carbsGoal) * 100)}% of ${carbsGoal}g daily goal`
          : undefined,
      color: COLORS.carbs,
    });
  }

  if (remainingCalories > 0 || (rawMacroSlices.length === 0 && calories > 0)) {
    const kcalValue =
      rawMacroSlices.length === 0 ? calories : remainingCalories;
    rawMacroSlices.push({
      name: rawMacroSlices.length === 0 ? 'Calories' : 'Other Calories',
      ringLabel: 'Recipe Macros',
      value: kcalValue,
      displayValue: `${kcalValue} kcal`,
      comparisonNote:
        calorieGoal !== null && rawMacroSlices.length === 0
          ? `${Math.round((calories / calorieGoal) * 100)}% of ${calorieGoal.toLocaleString()} kcal daily goal`
          : undefined,
      color: COLORS.calories,
    });
  }

  const totalMacroValue = rawMacroSlices.reduce((sum, s) => sum + s.value, 0);
  const slices: ChartSlice[] = rawMacroSlices.map((s) => ({
    ...s,
    sharePct:
      totalMacroValue > 0 ? Math.round((s.value / totalMacroValue) * 100) : 0,
  }));

  // Outer goal comparison ring
  const goalSlices: ChartSlice[] = [];
  let primaryGoalLabel = '';
  let primaryGoalPct = 0;

  if (calorieGoal !== null && calories > 0) {
    primaryGoalPct = Math.round((calories / calorieGoal) * 100);
    primaryGoalLabel = `${primaryGoalPct}% cal goal`;

    if (calories <= calorieGoal) {
      const remainingBudget = Math.max(0, calorieGoal - calories);
      goalSlices.push({
        name: 'Recipe Calories',
        ringLabel: 'Daily Calorie Goal',
        value: calories,
        displayValue: `${calories.toLocaleString()} / ${calorieGoal.toLocaleString()} kcal`,
        comparisonNote: `${primaryGoalPct}% of daily calorie target`,
        color: COLORS.calories,
        sharePct: primaryGoalPct,
      });
      if (remainingBudget > 0) {
        const remainingPct = Math.max(0, 100 - primaryGoalPct);
        goalSlices.push({
          name: 'Remaining Daily Budget',
          ringLabel: 'Daily Calorie Goal',
          value: remainingBudget,
          displayValue: `${remainingBudget.toLocaleString()} kcal left`,
          comparisonNote: `${remainingPct}% of ${calorieGoal.toLocaleString()} kcal goal remaining`,
          color: COLORS.goalTrack,
          sharePct: remainingPct,
        });
      }
    } else {
      const overAmount = calories - calorieGoal;
      const overShare = Math.round((overAmount / calories) * 100);
      const withinShare = Math.max(0, 100 - overShare);
      goalSlices.push({
        name: 'Daily Calorie Goal Met',
        ringLabel: 'Daily Calorie Goal',
        value: calorieGoal,
        displayValue: `${calorieGoal.toLocaleString()} kcal target`,
        comparisonNote: `100% of daily goal reached`,
        color: COLORS.goalMet,
        sharePct: withinShare,
      });
      goalSlices.push({
        name: 'Over Daily Goal',
        ringLabel: 'Daily Calorie Goal',
        value: overAmount,
        displayValue: `+${overAmount.toLocaleString()} kcal over`,
        comparisonNote: `${primaryGoalPct}% of ${calorieGoal.toLocaleString()} kcal goal`,
        color: COLORS.goalOver,
        sharePct: overShare,
      });
    }
  } else if (proteinGoal !== null || carbsGoal !== null) {
    // Compare set macronutrient goals when calorie goal is omitted
    const targetKcal =
      (proteinGoal !== null ? proteinGoal * 4 : 0) +
      (carbsGoal !== null ? carbsGoal * 4 : 0);
    const actualKcal =
      (proteinGoal !== null ? proteinKcal : 0) +
      (carbsGoal !== null ? carbsKcal : 0);

    if (targetKcal > 0 && actualKcal > 0) {
      primaryGoalPct = Math.round((actualKcal / targetKcal) * 100);
      primaryGoalLabel =
        proteinGoal !== null && carbsGoal === null
          ? `${Math.round((proteinGrams / proteinGoal) * 100)}% protein`
          : carbsGoal !== null && proteinGoal === null
            ? `${Math.round((carbsGrams / carbsGoal) * 100)}% carbs`
            : `${primaryGoalPct}% macro goal`;

      if (proteinGoal !== null && proteinGrams > 0) {
        const cappedProteinKcal = Math.min(proteinKcal, proteinGoal * 4);
        goalSlices.push({
          name: 'Recipe Protein vs. Goal',
          ringLabel: 'Daily Macro Goals',
          value: cappedProteinKcal,
          displayValue: `${proteinGrams}g / ${proteinGoal}g`,
          comparisonNote: `${Math.round((proteinGrams / proteinGoal) * 100)}% of daily protein goal`,
          color: proteinGrams > proteinGoal ? COLORS.goalOver : COLORS.protein,
          sharePct: Math.round((cappedProteinKcal / Math.max(targetKcal, actualKcal)) * 100),
        });
      }

      if (carbsGoal !== null && carbsGrams > 0) {
        const cappedCarbsKcal = Math.min(carbsKcal, carbsGoal * 4);
        goalSlices.push({
          name: 'Recipe Carbs vs. Goal',
          ringLabel: 'Daily Macro Goals',
          value: cappedCarbsKcal,
          displayValue: `${carbsGrams}g / ${carbsGoal}g`,
          comparisonNote: `${Math.round((carbsGrams / carbsGoal) * 100)}% of daily carbs goal`,
          color: carbsGrams > carbsGoal ? COLORS.goalOver : COLORS.carbs,
          sharePct: Math.round((cappedCarbsKcal / Math.max(targetKcal, actualKcal)) * 100),
        });
      }

      const coveredKcal = goalSlices.reduce((sum, s) => sum + s.value, 0);
      const remainingMacroKcal = Math.max(0, targetKcal - coveredKcal);
      if (remainingMacroKcal > 0) {
        goalSlices.push({
          name: 'Remaining Macro Goal',
          ringLabel: 'Daily Macro Goals',
          value: remainingMacroKcal,
          displayValue: `${remainingMacroKcal} kcal macro budget left`,
          comparisonNote: 'Remaining daily target for set macros',
          color: COLORS.goalTrack,
          sharePct: Math.max(0, Math.round((remainingMacroKcal / targetKcal) * 100)),
        });
      }
    }
  }

  if (slices.length === 0) {
    return null;
  }

  const showGoalRing = hasAnyGoal && goalSlices.length > 0;
  const ariaParts = [
    `Macro breakdown pie chart: ${calories} calories, ${proteinGrams}g protein, ${carbsGrams}g carbs`,
  ];
  if (calorieGoal !== null) {
    ariaParts.push(
      `${Math.round((calories / calorieGoal) * 100)}% of ${calorieGoal} calorie goal`,
    );
  }
  if (proteinGoal !== null) {
    ariaParts.push(
      `${Math.round((proteinGrams / proteinGoal) * 100)}% of ${proteinGoal}g protein goal`,
    );
  }
  if (carbsGoal !== null) {
    ariaParts.push(
      `${Math.round((carbsGrams / carbsGoal) * 100)}% of ${carbsGoal}g carbs goal`,
    );
  }

  return (
    <div className="nutrition-chart-column">
      <div
        className={`nutrition-chart-wrap ${showGoalRing ? 'has-goal-ring' : ''}`}
        role="img"
        aria-label={ariaParts.join('. ')}
      >
        <ResponsiveContainer width="100%" height="100%">
          <PieChart>
            {showGoalRing && (
              <Pie
                data={goalSlices}
                dataKey="value"
                nameKey="name"
                cx="50%"
                cy="50%"
                innerRadius={57}
                outerRadius={73}
                startAngle={90}
                endAngle={-270}
                paddingAngle={goalSlices.length > 1 ? 2 : 0}
                stroke="none"
                isAnimationActive={!isStreaming}
              >
                {goalSlices.map((slice) => (
                  <Cell key={`goal-${slice.name}`} fill={slice.color} />
                ))}
              </Pie>
            )}
            <Pie
              data={slices}
              dataKey="value"
              nameKey="name"
              cx="50%"
              cy="50%"
              innerRadius={showGoalRing ? 34 : 30}
              outerRadius={showGoalRing ? 51 : 52}
              paddingAngle={slices.length > 1 ? 3 : 0}
              stroke="none"
              isAnimationActive={!isStreaming}
            >
              {slices.map((slice) => (
                <Cell key={`macro-${slice.name}`} fill={slice.color} />
              ))}
            </Pie>
            <Tooltip content={<CustomTooltip />} />
          </PieChart>
        </ResponsiveContainer>
        {calories > 0 && (
          <div className="nutrition-chart-center" aria-hidden="true">
            <span className="nutrition-chart-kcal">{calories}</span>
            <span className="nutrition-chart-unit">
              {showGoalRing && primaryGoalLabel ? primaryGoalLabel : 'kcal'}
            </span>
          </div>
        )}
      </div>
      {showGoalRing && (
        <div className="nutrition-ring-legend" aria-hidden="true">
          <span>Inner: Macros</span>
          <span>Outer: Daily Goal</span>
        </div>
      )}
    </div>
  );
}
