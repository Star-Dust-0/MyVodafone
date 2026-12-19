package io.github.stardust.myvodafone.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** Saving, restoring and clearing the last reading. */
public class AccountCacheTest {
    private static final class Memory implements AccountCache.Storage {
        String value;

        @Override public String read() {
            return value;
        }

        @Override public void write(String written) {
            value = written;
        }

        @Override public void clear() {
            value = null;
        }
    }

    private static Account account() {
        List<UsageBucket> buckets = new ArrayList<>();
        buckets.add(new UsageBucket("FLEX", "فليكسات", "فليكس", 2849, 2850, 1, "20 يناير 2027", 26));
        buckets.add(new UsageBucket("MI", "الإنترنت", "ميجابايت", 15360, 20480, 5120, "20 يناير 2027", 26));
        return new Account("حسابي", "01012345678", "فليكس 70", "5", "جنيه", buckets, 1_700_000_000_000L);
    }

    @Test public void savesAndRestoresEveryFigure() {
        Memory storage = new Memory();
        AccountCache cache = new AccountCache(storage);
        cache.save(account());

        Account restored = cache.load();
        assertNotNull(restored);
        assertEquals("01012345678", restored.phone);
        assertEquals("فليكس 70", restored.planName);
        assertEquals("5", restored.balance);
        assertEquals("جنيه", restored.currency);
        assertEquals(1_700_000_000_000L, restored.readAtMillis);
        assertEquals(2, restored.buckets.size());
        assertEquals("الإنترنت", restored.buckets.get(1).titleAr);
        assertEquals(15360, restored.buckets.get(1).remaining);
        assertEquals(20480, restored.buckets.get(1).total);
        assertEquals("20 يناير 2027", restored.buckets.get(1).renewalDate);
        assertEquals(26, restored.buckets.get(1).daysToRenewal);
    }

    @Test public void clearingRemovesTheReading() {
        Memory storage = new Memory();
        AccountCache cache = new AccountCache(storage);
        cache.save(account());
        cache.clear();
        assertNull(storage.read());
        assertNull(cache.load());
    }

    @Test public void anUnreadableCopyIsNoReading() {
        Memory storage = new Memory();
        storage.value = "{not json";
        assertNull(new AccountCache(storage).load());
        assertTrue(new AccountCache(new Memory()).load() == null);
    }
}
