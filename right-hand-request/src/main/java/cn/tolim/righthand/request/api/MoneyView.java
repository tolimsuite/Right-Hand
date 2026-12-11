package cn.tolim.righthand.request.api;

import cn.tolim.righthand.communal.money.Money;

public record MoneyView(String amount, String currency) {

    public static MoneyView of(Money money) {
        return new MoneyView(money.amount().toPlainString(), money.currency().getCurrencyCode());
    }
}
