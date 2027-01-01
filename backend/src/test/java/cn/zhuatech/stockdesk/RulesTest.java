package cn.zhuatech.stockdesk;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RulesTest {
  @ParameterizedTest
  @ValueSource(strings = {"-1", "1e2", "01", "0", "1000000000", "1.25", " "})
  void invalid(String input) {
    assertThrows(Problem.class, () -> Book.quantity(input, false));
  }

  @Test
  void count() {
    assertEquals(0, Book.quantity("0", true));
  }

  @Test
  void money() {
    assertEquals(10001, Rules.money("100.01"));
    assertThrows(Problem.class, () -> Rules.money("0.001"));
  }

  @Test
  void bounds() {
    assertThrows(Problem.class, () -> Rules.check(-1, "库存"));
    assertThrows(Problem.class, () -> Rules.check(1000000000L, "库存"));
  }

  @Test
  void password() {
    assertThrows(Problem.class, () -> Rules.password("中".repeat(25)));
  }
}
