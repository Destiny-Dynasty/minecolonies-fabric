package probe;

import com.minecolonies.api.entity.ai.statemachine.states.IState;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickRateStateMachine;
import com.minecolonies.api.entity.ai.statemachine.tickratestatemachine.TickingTransition;

import java.util.ArrayList;
import java.util.Arrays;

/** Counts calls, without sleeping, over complete periods of the production scheduler. */
public final class AiScheduleBench
{
    private enum State implements IState { WORK }

    public static void main(final String[] args)
    {
        final int citizens = args.length == 0 ? 1024 : Integer.parseInt(args[0]);
        for (final int period : new int[] {2, 5, 10, 20, 50})
        {
            final int[] calls = new int[period * 3];
            final int[] tick = new int[1];
            final var cohort = new ArrayList<TickRateStateMachine<State>>(citizens);
            for (int id = 1; id <= citizens; ++id)
            {
                final var machine = new TickRateStateMachine<>(State.WORK, error -> { throw error; });
                machine.setInitialTickOffsetSeed((17L << 32) | id);
                machine.addTransition(new TickingTransition<>(State.WORK, () -> true, () -> {
                    ++calls[tick[0]];
                    return State.WORK;
                }, period));
                cohort.add(machine);
            }
            for (; tick[0] < calls.length; ++tick[0])
            {
                for (int i = 0; i < citizens; ++i) cohort.get(i).tick();
            }
            final var stats = Arrays.stream(calls).summaryStatistics();
            if (stats.getSum() != 3L * citizens) throw new AssertionError("Work changed " + stats);
            System.out.printf("period=%d subjects=%d min=%d peak=%d sum=%d first=%s%n", period, citizens,
              stats.getMin(), stats.getMax(), stats.getSum(), Arrays.toString(Arrays.copyOf(calls, period)));
        }
    }
}
