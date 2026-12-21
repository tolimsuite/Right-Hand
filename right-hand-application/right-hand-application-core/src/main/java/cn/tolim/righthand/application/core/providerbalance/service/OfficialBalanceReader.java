package cn.tolim.righthand.application.core.providerbalance.service;

import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

final class OfficialBalanceReader {
    private OfficialBalanceReader() {}

    static BigDecimal read(Map<String, Object> data, String currency, long now) {
        if (data == null)
            throw new ServiceException(
                    Messages.get("error.application_core.providerbalance.service.official_balance_reader.1"));
        if (data.containsKey("balanceInfos")) {
            Object raw = data.get("balanceInfos");
            if (!(raw instanceof List<?> rows))
                throw new ServiceException(
                        Messages.get("error.application_core.providerbalance.service.official_balance_reader.2"));
            BigDecimal selected = null;
            for (Object item : rows) {
                if (!(item instanceof Map<?, ?> row))
                    throw new ServiceException(
                            Messages.get("error.application_core.providerbalance.service.official_balance_reader.2"));
                if (currency != null && currency.equalsIgnoreCase(String.valueOf(row.get("currency")))) {
                    if (selected != null)
                        throw new ServiceException(Messages.get(
                                "error.application_core.providerbalance.service.official_balance_reader.3"));
                    selected = amount(row.get("total_balance"));
                }
            }
            if (selected == null)
                throw new ServiceException(
                        Messages.get("error.application_core.providerbalance.service.official_balance_reader.4"));
            return selected;
        }
        requireUnit(currency, data.get("unit"));
        if (data.containsKey("resource_pack_subscribe_infos")) {
            return resourceBalance(data, now);
        }
        return amount(data.get("balance"));
    }

    private static BigDecimal resourceBalance(Map<String, Object> data, long now) {
        Object raw = data.get("resource_pack_subscribe_infos");
        if (Boolean.FALSE.equals(data.get("balanceAvailable")) || !(raw instanceof List<?> rows) || rows.isEmpty()) {
            throw new ServiceException(
                    Messages.get("error.application_core.providerbalance.service.official_balance_reader.5"));
        }
        BigDecimal total = BigDecimal.ZERO;
        String dimension = null;
        for (Object item : rows) {
            if (!(item instanceof Map<?, ?> row))
                throw new ServiceException(
                        Messages.get("error.application_core.providerbalance.service.official_balance_reader.6"));
            String status = String.valueOf(row.get("status"));
            if (List.of("expired", "toBeOnline").contains(status)) continue;
            if (!List.of("online", "runOut").contains(status))
                throw new ServiceException(
                        Messages.get("error.application_core.providerbalance.service.official_balance_reader.7"));
            if (amount(row.get("effective_time")).compareTo(BigDecimal.valueOf(now)) > 0
                    || amount(row.get("invalid_time")).compareTo(BigDecimal.valueOf(now)) <= 0) continue;
            Object name = row.get("resource_pack_name");
            Object type = row.get("resource_pack_type");
            if (!(name instanceof String)
                    || ((String) name).isBlank()
                    || !(type instanceof String)
                    || !List.of("decreasing_total", "constant_period").contains(type)) {
                throw new ServiceException(
                        Messages.get("error.application_core.providerbalance.service.official_balance_reader.8"));
            }
            String current = name + "/" + type;
            if (dimension != null && !dimension.equals(current)) {
                throw new ServiceException(
                        Messages.get("error.application_core.providerbalance.service.official_balance_reader.9"));
            }
            dimension = current;
            total = total.add(amount(row.get("remaining_quantity")));
        }
        return total;
    }

    static void requireUnit(String configured, Object actual) {
        if (!(actual instanceof String unit)
                || unit.isBlank()
                || configured == null
                || !configured.equalsIgnoreCase(unit)) {
            throw new ServiceException(
                    Messages.get("error.application_core.providerbalance.service.official_balance_reader.10"));
        }
    }

    private static BigDecimal amount(Object value) {
        try {
            if (!(value instanceof Number) && !(value instanceof String)) throw new NumberFormatException();
            return new BigDecimal(value.toString().trim());
        } catch (NumberFormatException ex) {
            throw new ServiceException(
                    Messages.get("error.application_core.providerbalance.service.official_balance_reader.11"));
        }
    }
}
