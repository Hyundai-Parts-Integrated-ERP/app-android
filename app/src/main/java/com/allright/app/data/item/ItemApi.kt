package com.allright.app.data.item

import com.allright.app.core.model.Item
import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query

/** server-item의 부품 API. */
interface ItemApi {

    /**
     * 트래커 #9. [code]와 바코드, SKU 순으로 정확히 같은 부품을 찾는다(대소문자도 같아야 함).
     * 앞뒤 공백은 서버가 지운다. 없으면 404 ITEM_NOT_FOUND, 사용 중지 부품도 `active = false`로 준다.
     */
    @GET("api/v1/item/items/lookup")
    suspend fun lookup(@Query("code") code: String): ItemResponse
}

/** 부품 한 건. 서버가 함께 주는 설명·등록 시각·버전은 앱이 쓰지 않아 받지 않는다. */
@Serializable
data class ItemResponse(
    val sku: String,
    val name: String,
    val category: String,
    val unit: String,
    val unitPrice: Long,
    val safetyStock: Int,
    val barcode: String? = null,
    val active: Boolean,
)

fun ItemResponse.toModel() = Item(
    sku = sku,
    name = name,
    category = category,
    unit = unit,
    unitPrice = unitPrice,
    safetyStock = safetyStock,
    barcode = barcode,
    active = active,
)
