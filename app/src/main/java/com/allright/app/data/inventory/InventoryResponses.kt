package com.allright.app.data.inventory

import com.allright.app.core.model.FieldOutboundRequest
import com.allright.app.core.model.FieldOutboundResult
import com.allright.app.core.model.MobileSummary
import com.allright.app.core.model.MovementSource
import com.allright.app.core.model.Stock
import com.allright.app.core.model.StockItemDetail
import com.allright.app.core.model.StockMovement
import com.allright.app.core.model.StockMovementType
import com.allright.app.core.model.StockSummary
import com.allright.app.core.model.UsageReason
import com.allright.app.core.model.Warehouse
import com.allright.app.core.model.WarehouseStock
import com.allright.app.core.model.WarehouseType
import com.allright.app.core.model.WorkLogEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

// 서버 재고 API의 요청·응답 모양과, 앱 모델로 바꾸는 방법.
// 서버가 비워 보낼 수 있는 값(부품명·단위·안전재고 등)은 여기서 화면이 쓰는 기본값으로 채운다.

/** 홈 요약. 발주 서비스가 응답하지 않으면 `awaitingReceiptCount`가 null이고 `unavailableServices`에 SALES가 온다. */
@Serializable
data class MobileSummaryResponse(
    val awaitingReceiptCount: Int? = null,
    val lowStockSkuCount: Int,
    val recentMovements: List<MobileMovementResponse> = emptyList(),
    val unavailableServices: List<String> = emptyList(),
)

/** 홈 최근 활동 한 건. 단위가 없고, 부품 서비스에서 찾지 못하면 부품명이 null이다. */
@Serializable
data class MobileMovementResponse(
    val id: Long,
    val occurredAt: String,
    val type: StockMovementType,
    val quantity: Int,
    val sku: String,
    val itemName: String? = null,
)

@Serializable
data class WarehouseResponse(
    val code: String,
    val name: String,
    val type: WarehouseType,
    val supplyWarehouseCode: String? = null,
    val active: Boolean,
)

/** 창고 하나의 부품 하나 재고. 목록·단건·출고 결과가 같은 모양이다. */
@Serializable
data class StockResponse(
    val sku: String,
    val itemName: String? = null,
    val unit: String? = null,
    val itemActive: Boolean? = null,
    val warehouseCode: String,
    val warehouseName: String,
    val currentQuantity: Int,
    val availableQuantity: Int,
    val safetyStock: Int? = null,
    val version: Long,
)

@Serializable
data class StockSummaryResponse(
    val totalSku: Int,
    val lowStockCount: Int,
    val outOfStockCount: Int,
)

@Serializable
data class StockItemDetailResponse(
    val sku: String,
    val itemName: String,
    val category: String,
    val unit: String,
    val itemActive: Boolean,
    val warehouses: List<WarehouseStockResponse> = emptyList(),
    val recentMovements: List<ItemMovementResponse> = emptyList(),
)

@Serializable
data class WarehouseStockResponse(
    val warehouseCode: String,
    val warehouseName: String,
    val currentQuantity: Int,
    val availableQuantity: Int,
    val safetyStock: Int? = null,
)

/** 부품 상세의 이동 한 건. 부품 코드·이름·단위는 상세 응답 쪽에 있다. */
@Serializable
data class ItemMovementResponse(
    val id: Long,
    val occurredAt: String,
    val type: StockMovementType,
    val quantity: Int,
)

/** 재고 이동 이력 한 건(출고 결과 등). 줄면 수량이 음수다. */
@Serializable
data class StockMovementResponse(
    val id: Long,
    val occurredAt: String,
    val type: StockMovementType,
    val quantity: Int,
    val sku: String,
    val itemName: String? = null,
    val unit: String? = null,
)

/**
 * 내 작업 이력 한 건. 부품 서비스에서 찾지 못하면 부품명·단위가 null이다.
 * 현장 출고면 `reasonCode`에 사용 사유(REPAIR 등)가 온다. 처리자 이름은 서버가 아직 비워 보내 받지 않는다.
 */
@Serializable
data class MyMovementResponse(
    val id: Long,
    val occurredAt: String,
    val sku: String,
    val itemName: String? = null,
    val unit: String? = null,
    val warehouseName: String,
    val type: StockMovementType,
    val quantity: Int,
    val sourceType: MovementSource,
    val sourceNo: String? = null,
    val reasonCode: String? = null,
    val memo: String? = null,
)

@Serializable
data class FieldOutboundBody(
    val sku: String,
    val warehouseCode: String,
    val quantity: Int,
    val usageReason: UsageReason,
    val workOrderNo: String? = null,
    val memo: String? = null,
)

/** 현장 출고 결과. 줄어든 뒤의 재고와 새로 생긴 이력. */
@Serializable
data class FieldStockResponse(
    val stock: StockResponse,
    val movement: StockMovementResponse,
)

fun MobileSummaryResponse.toModel() = MobileSummary(
    awaitingReceiptCount = awaitingReceiptCount,
    lowStockSkuCount = lowStockSkuCount,
    recentMovements = recentMovements.map {
        StockMovement(
            id = it.id,
            occurredAt = parseTime(it.occurredAt),
            type = it.type,
            quantity = it.quantity,
            sku = it.sku,
            itemName = it.itemName ?: it.sku,
        )
    },
)

fun WarehouseResponse.toModel() = Warehouse(
    code = code,
    name = name,
    type = type,
    supplyWarehouseCode = supplyWarehouseCode,
    active = active,
)

/** 부품명이 없으면 SKU로, 안전재고가 없으면 0(부족 판단 안 함)으로, 사용 여부가 없으면 사용 중으로 본다. */
fun StockResponse.toModel() = Stock(
    sku = sku,
    itemName = itemName ?: sku,
    unit = unit.orEmpty(),
    warehouseCode = warehouseCode,
    warehouseName = warehouseName,
    currentQuantity = currentQuantity,
    availableQuantity = availableQuantity,
    safetyStock = safetyStock ?: 0,
    version = version,
    itemActive = itemActive ?: true,
)

fun StockSummaryResponse.toModel() = StockSummary(
    totalSku = totalSku,
    lowStockCount = lowStockCount,
    outOfStockCount = outOfStockCount,
)

fun StockItemDetailResponse.toModel() = StockItemDetail(
    sku = sku,
    itemName = itemName,
    category = category,
    unit = unit,
    itemActive = itemActive,
    warehouses = warehouses.map {
        WarehouseStock(
            warehouseCode = it.warehouseCode,
            warehouseName = it.warehouseName,
            currentQuantity = it.currentQuantity,
            availableQuantity = it.availableQuantity,
            safetyStock = it.safetyStock ?: 0,
        )
    },
    recentMovements = recentMovements.map {
        StockMovement(
            id = it.id,
            occurredAt = parseTime(it.occurredAt),
            type = it.type,
            quantity = it.quantity,
            sku = sku,
            itemName = itemName,
            unit = unit,
        )
    },
)

fun StockMovementResponse.toModel() = StockMovement(
    id = id,
    occurredAt = parseTime(occurredAt),
    type = type,
    quantity = quantity,
    sku = sku,
    itemName = itemName ?: sku,
    unit = unit,
)

/** 부품명이 없으면 SKU로 쓴다. 사용 사유는 현장 출고일 때만 읽고, 모르는 값이면 null이다. */
fun MyMovementResponse.toWorkLogEntry() = WorkLogEntry(
    id = id,
    occurredAt = parseTime(occurredAt),
    type = type,
    quantity = quantity,
    sku = sku,
    itemName = itemName ?: sku,
    unit = unit,
    warehouseName = warehouseName,
    source = sourceType,
    sourceNo = sourceNo,
    usageReason = reasonCode
        ?.takeIf { sourceType == MovementSource.FIELD_OUTBOUND }
        ?.let { code -> UsageReason.entries.firstOrNull { it.name == code } },
    memo = memo,
)

fun FieldStockResponse.toModel() = FieldOutboundResult(
    stock = stock.toModel(),
    movement = movement.toModel(),
)

fun FieldOutboundRequest.toBody() = FieldOutboundBody(
    sku = sku,
    warehouseCode = warehouseCode,
    quantity = quantity,
    usageReason = usageReason,
    workOrderNo = workOrderNo,
    memo = memo,
)

/**
 * 서버 시각(`2026-12-10T01:38:07.125923Z`)을 읽는다. 읽을 수 없으면 응답 모양이 틀린 것으로 보고
 * [SerializationException]을 던져, `apiCall` 안에서 바꿀 때 다른 응답 오류처럼 처리되게 한다.
 */
private fun parseTime(value: String): OffsetDateTime =
    try {
        OffsetDateTime.parse(value)
    } catch (e: DateTimeParseException) {
        throw SerializationException("시각을 읽을 수 없습니다: $value", e)
    }
