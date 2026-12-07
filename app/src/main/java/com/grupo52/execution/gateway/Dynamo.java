package com.grupo52.execution.gateway;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;

// conversões curtas entre os tipos do java e os AttributeValue
public final class Dynamo {

    // tamanho fixo para a ordenação por string bater com a do tempo
    private static final DateTimeFormatter INSTANTE = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

    public static final String PK = "pk";
    public static final String SK = "sk";
    public static final String DADOS = "DADOS";

    private Dynamo() {}

    public static AttributeValue s(String v) {
        return AttributeValue.fromS(v);
    }

    public static AttributeValue n(Number v) {
        return AttributeValue.fromN(v instanceof BigDecimal b ? b.toPlainString() : v.toString());
    }

    public static Map<String, AttributeValue> chave(String pk, String sk) {
        return Map.of(PK, s(pk), SK, s(sk));
    }

    public static Map<String, AttributeValue> chave(String pk) {
        return Map.of(PK, s(pk));
    }

    public static String instante(Instant i) {
        return INSTANTE.format(i);
    }

    public static Instant instante(String v) {
        return v == null ? null : Instant.from(INSTANTE.parse(v));
    }

    public static String texto(Map<String, AttributeValue> item, String nome) {
        AttributeValue v = item.get(nome);
        return v == null || v.s() == null ? null : v.s();
    }

    public static Integer inteiro(Map<String, AttributeValue> item, String nome) {
        AttributeValue v = item.get(nome);
        return v == null || v.n() == null ? null : Integer.valueOf(v.n());
    }

    public static Long longo(Map<String, AttributeValue> item, String nome) {
        AttributeValue v = item.get(nome);
        return v == null || v.n() == null ? null : Long.valueOf(v.n());
    }

    public static BigDecimal decimal(Map<String, AttributeValue> item, String nome) {
        AttributeValue v = item.get(nome);
        return v == null || v.n() == null ? null : new BigDecimal(v.n());
    }

    // monta um item ignorando os valores nulos
    public static final class Item {
        private final Map<String, AttributeValue> mapa = new HashMap<>();

        public Item s(String nome, String v) {
            if (v != null) mapa.put(nome, Dynamo.s(v));
            return this;
        }

        public Item n(String nome, Number v) {
            if (v != null) mapa.put(nome, Dynamo.n(v));
            return this;
        }

        public Map<String, AttributeValue> mapa() {
            return mapa;
        }
    }

    public static Item item(String pk, String sk) {
        return new Item().s(PK, pk).s(SK, sk);
    }
}
