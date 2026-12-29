package com.example

import com.example.data.CashOperator
import com.example.data.SmsParser
import com.example.data.TariffTables
import com.example.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsParserTest {

    @Test
    fun parseMvolaDepot_matchesSheetExampleExactly() {
        val sms = "Vous avez credite JEAN HONORE (0340328503) de 31 300 Ar le 01/06/26 a 08:29. Bonus: 292 Ar. Solde : 3 444 747 Ar. Frais: 500 Ar. Ref: 1439414360"
        val parsed = SmsParser.parse("MVola", sms)
        assertNotNull(parsed)
        parsed!!
        assertEquals(CashOperator.MVOLA, parsed.operator)
        assertEquals(TxType.DEPOT, parsed.txType)
        assertEquals(31_300L, parsed.amount)
        assertEquals(292L, parsed.commission)
        assertEquals(500L, parsed.frais)
        assertEquals(3_444_747L, parsed.balanceAfter)
        assertEquals("0340328503", parsed.customerPhone)
        assertEquals("JEAN HONORE", parsed.customerName)
        assertEquals("2026-06-01", parsed.dateKey)
        assertEquals("08:29", parsed.smsTime)
        assertEquals("1439414360", parsed.smsRef)
        assertTrue(parsed.isCashIn)

        // Exact profit from user's sheet cell M2: 2600 - 1300 - 500 + 292 = 1092
        val internalProfit = TariffTables.computeInternalProfit(
            parsed.operator, parsed.txType, parsed.amount, parsed.commission, parsed.frais
        )
        assertEquals(1_092L, internalProfit)
    }

    @Test
    fun parseMvolaDepot_spacedSolde() {
        val sms = "Vous avez credite Manamiharisoa Estelle (0383456967) de 40 000 Ar le 21/12/26 a 16:21. Bonus:292 Ar. Solde : 1 0186 Ar. Ref: 13078047248"
        val parsed = SmsParser.parse("MVola", sms)
        assertNotNull(parsed)
        parsed!!
        assertEquals(40_000L, parsed.amount)
        assertEquals(292L, parsed.commission)
        assertEquals(10_186L, parsed.balanceAfter)
        assertEquals("13078047248", parsed.smsRef)
    }

    @Test
    fun parseMvolaRetrait() {
        val sms = "50 000 Ar recu de Andriniaina 0382281392 le 04/08/26 a 17:28. Bonus:500 Ar. Solde: 3 047 682 Ar. Ref: 4879212835."
        val parsed = SmsParser.parse("MVola", sms)
        assertNotNull(parsed)
        parsed!!
        assertEquals(CashOperator.MVOLA, parsed.operator)
        assertEquals(TxType.RETRAIT, parsed.txType)
        assertEquals(50_000L, parsed.amount)
        assertEquals(500L, parsed.commission)
        assertEquals(3_047_682L, parsed.balanceAfter)
        assertEquals("4879212835", parsed.smsRef)
        assertFalse(parsed.isCashIn)
    }

    @Test
    fun parseMvolaCreditYas() {
        val sms = "Achat de credit YAS reussi: 3 600 Ar pour 0384628906. Frais: 0 Ar. Bonus:171 Ar. Solde MVola : 1 062 227 Ar. Ref: 11998175984"
        val parsed = SmsParser.parse("MVola", sms)
        assertNotNull(parsed)
        parsed!!
        assertEquals(CashOperator.MVOLA, parsed.operator)
        assertEquals(TxType.CREDIT, parsed.txType)
        assertEquals(3_600L, parsed.amount)
        assertEquals(171L, parsed.commission)
        assertEquals(1_062_227L, parsed.balanceAfter)
        assertEquals("11998175984", parsed.smsRef)
    }

    @Test
    fun parseMvolaJirama() {
        val sms = "9 434 Ar envoye a JIRAMA le 21/12/26 a 17:04. Raison: Achat credit JIRAMA EA. Solde : 776 353 Ar. Ref : 13081306122"
        val parsed = SmsParser.parse("MVola", sms)
        assertNotNull(parsed)
        parsed!!
        assertEquals(CashOperator.MVOLA, parsed.operator)
        assertEquals(TxType.JIRAMA, parsed.txType)
        assertEquals(9_434L, parsed.amount)
        assertEquals(776_353L, parsed.balanceAfter)
        assertEquals("13081306122", parsed.smsRef)
    }

    @Test
    fun parseMvolaTransfers() {
        val smsIn = "2 000 Ar recu de RAZAFINARIVO 0349541634 le 21/12/26 a 15:44. Raison: 2. Solde: 1 120 358 Ar. Ref 13075196775"
        val parsedIn = SmsParser.parse("MVola", smsIn)
        assertNotNull(parsedIn)
        assertEquals(TxType.TRANSFERT, parsedIn!!.txType)
        assertEquals(2_000L, parsedIn.amount)
        assertFalse(parsedIn.isCashIn)

        val smsOut = "2 000 Ar envoye a TSIORY 0387661205 le 21/12/26 a 15:44. Frais: 25 Ar. Raison: 2. Solde: 656 480 Ar. Ref: 13075196775"
        val parsedOut = SmsParser.parse("MVola", smsOut)
        assertNotNull(parsedOut)
        assertEquals(TxType.TRANSFERT, parsedOut!!.txType)
        assertEquals(2_000L, parsedOut.amount)
        assertEquals(25L, parsedOut.frais)
        assertTrue(parsedOut.isCashIn)
    }

    @Test
    fun parseOrangeMoneyAllFormats() {
        val depot1 = SmsParser.parse(
            "OrangeMoney",
            "Depot de 1000 Ar pour FANO (0325930748) réussi. Commission : 8.0 Ar. Nouveau solde: 5135 Ar. Trans Id: CI261211.0754.B99820."
        )
        assertNotNull(depot1)
        assertEquals(CashOperator.ORANGE, depot1!!.operator)
        assertEquals(TxType.DEPOT, depot1.txType)
        assertEquals(1_000L, depot1.amount)
        assertEquals(8L, depot1.commission)
        assertEquals(5_135L, depot1.balanceAfter)
        assertEquals("07:54", depot1.smsTime)

        val depot2 = SmsParser.parse(
            "OrangeMoney",
            "Depot de 130000 Ar vers le 0328627671 reussi. Commission: 735 Ar. Nouveau Solde : 1090890 Ar. Trans Id: CI261201.1750.A96277."
        )
        assertNotNull(depot2)
        assertEquals(130_000L, depot2!!.amount)
        assertEquals(735L, depot2.commission)

        val retrait = SmsParser.parse(
            "OrangeMoney",
            "Retrait de 0377605082 reussi. Montant: 20000 Ar. Commission: 254 Ar. Nouveau Solde 340727 Ar. Trans ID: CO261204.0721.C12167."
        )
        assertNotNull(retrait)
        assertEquals(TxType.RETRAIT, retrait!!.txType)
        assertEquals(20_000L, retrait.amount)
        assertEquals(254L, retrait.commission)
        assertFalse(retrait.isCashIn)

        val trOut = SmsParser.parse(
            "OrangeMoney",
            "Votre transfert de 1890000 Ar vers 0328686976 est reussi. Frais: 0 Ar. Nouveau Solde: 145102 Ar. Trans Id: PP261202.1030.C08815."
        )
        assertNotNull(trOut)
        assertEquals(TxType.TRANSFERT, trOut!!.txType)
        assertEquals(1_890_000L, trOut.amount)
        assertTrue(trOut.isCashIn)

        val trIn = SmsParser.parse(
            "OrangeMoney",
            "Vous avez recu un transfert de 5000Ar venant du 0327759018 Nouveau Solde: 751785Ar. Trans Id: PP261206.1359.A57448."
        )
        assertNotNull(trIn)
        assertEquals(TxType.TRANSFERT, trIn!!.txType)
        assertEquals(5_000L, trIn.amount)
        assertFalse(trIn.isCashIn)

        val credit = SmsParser.parse(
            "OrangeMoney",
            "Votre achat de credit Orange de 500Ar est reussi. Nouveau Solde 34958Ar. TransId RC261204.0941.D53489."
        )
        assertNotNull(credit)
        assertEquals(TxType.CREDIT, credit!!.txType)
        assertEquals(500L, credit.amount)
        assertEquals(34_958L, credit.balanceAfter)

        val jirama = SmsParser.parse(
            "OrangeMoney",
            "Paiement JIRAMA reussi , Numero : 257261126336042 Nov 2026 de 5991.0 Ar Nom: HANITRI . Commision : 153.0Ar. Solde : 13104.0Ar. TransId : PP261203.1227.A01234."
        )
        assertNotNull(jirama)
        assertEquals(CashOperator.ORANGE, jirama!!.operator)
        assertEquals(TxType.JIRAMA, jirama.txType)
        assertEquals(5_991L, jirama.amount)
        assertEquals(153L, jirama.commission)
        assertEquals(13_104L, jirama.balanceAfter)
    }

    @Test
    fun parseAirtelMoneyAllFormats() {
        val depot = SmsParser.parse(
            "AirtelMoney",
            "Depot de Ar10000 pour Tolotriniaina FANOMEZANTSOA *32910698.Commission 170 Ar.Solde Ar981337 ID:CI261204.0825.E10392"
        )
        assertNotNull(depot)
        assertEquals(CashOperator.AIRTEL, depot!!.operator)
        assertEquals(TxType.DEPOT, depot.txType)
        assertEquals(10_000L, depot.amount)
        assertEquals(170L, depot.commission)
        assertEquals(981_337L, depot.balanceAfter)

        val retrait = SmsParser.parse(
            "AirtelMoney",
            "Vous avez recu 10000 Ar de *37868727 avec commission 100Ar. Solde est 744347 Ar. ID: CO261203.1650.C36251"
        )
        assertNotNull(retrait)
        assertEquals(TxType.RETRAIT, retrait!!.txType)
        assertEquals(10_000L, retrait.amount)
        assertEquals(100L, retrait.commission)
        assertFalse(retrait.isCashIn)

        val trOut = SmsParser.parse(
            "AirtelMoney",
            "Vous avez transfere Ar 15000 au 333795386 pour y. Nouveau solde Ar 1592893. Frais: Ar 0. Id: PP261221.1445.C33055"
        )
        assertNotNull(trOut)
        assertEquals(TxType.TRANSFERT, trOut!!.txType)
        assertEquals(15_000L, trOut.amount)
        assertTrue(trOut.isCashIn)

        val trIn = SmsParser.parse(
            "AirtelMoney",
            "Vous avez recu Ar 5000 du 333795386 pour 1. Votre solde est Ar 1607893. Id: PP261221.1443.C32981"
        )
        assertNotNull(trIn)
        assertEquals(TxType.TRANSFERT, trIn!!.txType)
        assertEquals(5_000L, trIn.amount)
        assertFalse(trIn.isCashIn)

        val credit = SmsParser.parse(
            "AirtelMoney",
            "Recharge de 1000 Ar envoyee au 331602733. Commission 50 Ar. Solde  794187 Ar. ID MO261204.1005.E07010"
        )
        assertNotNull(credit)
        assertEquals(TxType.CREDIT, credit!!.txType)
        assertEquals(1_000L, credit.amount)
        assertEquals(50L, credit.commission)
        assertEquals(794_187L, credit.balanceAfter)
    }

    @Test
    fun verifyTariffTablesAndJiramaProfit() {
        val sendTier = TariffTables.findSendWithdrawTier(31_300L)
        assertNotNull(sendTier)
        assertEquals(2_600L, sendTier!!.sendAndWithdrawFee)
        assertEquals(1_300L, sendTier.withdrawFee)

        val jiramaTier = TariffTables.findJiramaTier(3_000L)
        assertNotNull(jiramaTier)
        assertEquals(67L, jiramaTier!!.bonus)
        // Exact value from user's sheet cell O25: 600 - 500 + 67 = 167
        assertEquals(167L, jiramaTier.profit)

        // Orange/Airtel Dépôt with editable frais uses same formula: 2600 - 1300 - 400 + 200 = 1100
        val orangeProfit = TariffTables.computeInternalProfit(
            CashOperator.ORANGE, TxType.DEPOT, 31_300L, 200L, 400L
        )
        assertEquals(1_100L, orangeProfit)
    }

    @Test
    fun verifyNeedsFraisReviewFlag() {
        val mvolaDepot = SmsParser.parse(
            "MVola",
            "Vous avez credite Manamiharisoa Estelle (0383456967) de 40 000 Ar le 21/12/26 a 16:21. Bonus:292 Ar. Solde : 1 0186 Ar. Ref: 13078047248"
        )!!
        assertFalse(mvolaDepot.needsFraisReview)

        val orangeDepot = SmsParser.parse(
            "OrangeMoney",
            "Depot de 1000 Ar pour FANO (0325930748) réussi. Commission : 8.0 Ar. Nouveau solde: 5135 Ar. Trans Id: CI261211.0754.B99820."
        )!!
        assertTrue(orangeDepot.needsFraisReview)

        val airtelDepot = SmsParser.parse(
            "AirtelMoney",
            "Depot de Ar10000 pour Tolotriniaina FANOMEZANTSOA *32910698.Commission 170 Ar.Solde Ar981337 ID:CI261204.0825.E10392"
        )!!
        assertTrue(airtelDepot.needsFraisReview)

        val mvolaTransferOutWithFrais = SmsParser.parse(
            "MVola",
            "2 000 Ar envoye a TSIORY 0387661205 le 21/12/26 a 15:44. Frais: 25 Ar. Raison: 2. Solde: 656 480 Ar. Ref: 13075196775"
        )!!
        assertFalse(mvolaTransferOutWithFrais.needsFraisReview)

        val mvolaTransferInNoFrais = SmsParser.parse(
            "MVola",
            "2 000 Ar recu de RAZAFINARIVO 0349541634 le 21/12/26 a 15:44. Raison: 2. Solde: 1 120 358 Ar. Ref 13075196775"
        )!!
        assertTrue(mvolaTransferInNoFrais.needsFraisReview)
    }

    @Test
    fun verifyComputeBalancesUsesSmsBalanceAfterInsteadOfCancellingToZero() {
        val acc = com.example.data.UserAccount(
            openingCash = 0L,
            openingMvola = 0L,
            openingOrange = 0L,
            openingAirtel = 0L,
        )
        val txs = listOf(
            com.example.data.CashTransaction(
                id = "1",
                dateKey = "2026-12-21",
                smsTime = "10:00",
                operator = CashOperator.MVOLA.name,
                txType = TxType.DEPOT.name,
                amount = 100_000L,
                commission = 500L,
                balanceAfter = 1_500_000L,
            ),
            com.example.data.CashTransaction(
                id = "2",
                dateKey = "2026-12-21",
                smsTime = "11:00",
                operator = CashOperator.ORANGE.name,
                txType = TxType.DEPOT.name,
                amount = 50_000L,
                commission = 250L,
                balanceAfter = 300_000L,
                frais = 0L,
            ),
            com.example.data.CashTransaction(
                id = "3",
                dateKey = "2026-12-21",
                smsTime = "12:00",
                operator = CashOperator.AIRTEL.name,
                txType = TxType.TRANSFERT.name,
                note = "Afindra Miditra (azo)",
                amount = 20_000L,
                balanceAfter = 200_000L,
                frais = 0L,
            ),
        )
        val bal = com.example.data.computeBalances(acc, txs, todayKey = "2026-12-21")
        assertTrue(bal.usingSmsMvola)
        assertTrue(bal.usingSmsOrange)
        assertTrue(bal.usingSmsAirtel)
        assertEquals(1_500_000L, bal.mvola)
        assertEquals(300_000L, bal.orange)
        assertEquals(200_000L, bal.airtel)
        assertEquals(130_000L, bal.cash) // +100k +50k -20k
        assertEquals(2_130_000L, bal.totalBalance)
        assertEquals(2, bal.pendingFraisCount) // Orange Dépôt + Airtel Transfert
        assertEquals(2, bal.allCategories.depotCount)
        assertEquals(150_000L, bal.allCategories.depotAmount)
        assertEquals(1, bal.allCategories.transferInCount)
        assertEquals(20_000L, bal.allCategories.transferInAmount)
    }

    @Test
    fun verifyTsisyZeroAndVolaMialaProfitTotals() {
        // Matches user photo 1: Airtel Dépôt 120 000 Ar, Bonus 800 Ar, Vola miala 1 900 Ar -> 5800 - 3400 - 1900 + 800 = 1300
        val profitWithFrais = TariffTables.computeInternalProfit(
            operator = CashOperator.AIRTEL,
            txType = TxType.DEPOT,
            amount = 120_000L,
            commissionOrBonus = 800L,
            frais = 1_900L,
            applyFeeTable = true,
        )
        assertEquals(1_300L, profitWithFrais)

        // Matches user photo 2: Airtel Dépôt 120 000 Ar, Bonus 800 Ar, Tsisy (0 Ar) -> table NOT applied -> 800
        val profitTsisy = TariffTables.computeInternalProfit(
            operator = CashOperator.AIRTEL,
            txType = TxType.DEPOT,
            amount = 120_000L,
            commissionOrBonus = 800L,
            frais = 0L,
            applyFeeTable = false,
        )
        assertEquals(800L, profitTsisy)

        // Default applyFeeTable also handles Tsisy (0 Ar) vs Vola miala > 0 automatically
        assertEquals(800L, TariffTables.computeInternalProfit(CashOperator.AIRTEL, TxType.DEPOT, 120_000L, 800L, 0L))
        assertEquals(1_300L, TariffTables.computeInternalProfit(CashOperator.AIRTEL, TxType.DEPOT, 120_000L, 800L, 1_900L))

        val txs = listOf(
            com.example.data.CashTransaction(
                id = "a1",
                dateKey = "2026-12-22",
                operator = CashOperator.AIRTEL.name,
                txType = TxType.DEPOT.name,
                amount = 120_000L,
                commission = 800L,
                frais = 1_900L,
                internalNetDelta = 1_300L,
                internalSyncFlag = com.example.data.SYNC_FLAG_FRAIS_VERIFIED,
            ),
            com.example.data.CashTransaction(
                id = "a2",
                dateKey = "2026-12-22",
                operator = CashOperator.AIRTEL.name,
                txType = TxType.DEPOT.name,
                amount = 120_000L,
                commission = 800L,
                frais = 0L,
                // Legacy cached row that wrongly stored table profit (5800 - 3400 + 800 = 3200)
                internalNetDelta = 3_200L,
                internalSyncFlag = com.example.data.SYNC_FLAG_FRAIS_VERIFIED,
            ),
        )
        val bal = com.example.data.computeBalances(null, txs, todayKey = "2026-12-22")
        assertEquals(2_100L, bal.todayCommission)
        assertEquals(2_100L, bal.totalCommission)
        assertEquals(0, bal.pendingFraisCount)

        val report = com.example.data.computePeriodReport(txs, "2026-12-22", com.example.data.ReportPeriod.DAY)
        assertEquals(2_100L, report.totalCommission)
    }

    @Test
    fun verifyMvolaRow55WithFraisAndRow56WithoutFrais() {
        // Row 55 from user's Excel screenshot ("Sms Mvola 1"): HAS Frais: 70 Ar -> apply tariff table
        val row55 = "Vous avez credite Tsiory A (0386364757) de 3 150 Ar le 04/08/26 a 15:18. Bonus: 67 Ar. Solde : 3 0 274 Ar. Frais: 70 Ar. Ref: 4871053382"
        val parsed55 = SmsParser.parse("MVola", row55)
        assertNotNull(parsed55)
        parsed55!!
        assertEquals(3_150L, parsed55.amount)
        assertEquals(67L, parsed55.commission)
        assertEquals(70L, parsed55.frais)
        assertEquals(30_274L, parsed55.balanceAfter)
        assertEquals("4871053382", parsed55.smsRef)
        // Tier 1000..5150: 500 - 150 - 70 + 67 = 347 Ar
        val profit55 = TariffTables.computeInternalProfit(
            parsed55.operator, parsed55.txType, parsed55.amount, parsed55.commission, parsed55.frais
        )
        assertEquals(347L, profit55)

        // Row 56 from user's Excel screenshot ("Sms Mvola 1"): NO Frais -> Bonus ONLY (no tariff table!)
        val row56 = "Vous avez credite Estelle (0383456967) de 40 000 Ar le 21/12/26 a 16:21. Bonus:292 Ar. Solde : 1 0186 Ar. Ref: 13078047248"
        val parsed56 = SmsParser.parse("MVola", row56)
        assertNotNull(parsed56)
        parsed56!!
        assertEquals(40_000L, parsed56.amount)
        assertEquals(292L, parsed56.commission)
        assertEquals(0L, parsed56.frais)
        assertEquals(10_186L, parsed56.balanceAfter)
        assertEquals("13078047248", parsed56.smsRef)
        val profit56 = TariffTables.computeInternalProfit(
            parsed56.operator, parsed56.txType, parsed56.amount, parsed56.commission, parsed56.frais
        )
        assertEquals(292L, profit56)

        // Legacy cached MVola Dépôt row without frais should also use bonus only via effectiveProfit()
        val legacyMvolaNoFrais = com.example.data.CashTransaction(
            id = "mv56",
            dateKey = "2026-12-21",
            operator = CashOperator.MVOLA.name,
            txType = TxType.DEPOT.name,
            amount = 40_000L,
            commission = 292L,
            frais = 0L,
            internalNetDelta = 1_592L,
        )
        assertEquals(292L, com.example.data.computeBalances(null, listOf(legacyMvolaNoFrais), "2026-12-21").totalCommission)
    }

    @Test
    fun verifyTotalFloatIsSumOfThreeMobileMoneyBalances() {
        val acc = com.example.data.UserAccount(openingCash = 0L, openingMvola = 0L, openingOrange = 0L, openingAirtel = 0L)
        val txs = listOf(
            com.example.data.CashTransaction(
                id = "1",
                dateKey = "2026-12-23",
                operator = CashOperator.MVOLA.name,
                txType = TxType.RETRAIT.name,
                amount = 2_800_000L,
                balanceAfter = 1_643_461L,
            ),
            com.example.data.CashTransaction(
                id = "2",
                dateKey = "2026-12-23",
                operator = CashOperator.ORANGE.name,
                txType = TxType.DEPOT.name,
                amount = 10_000L,
                balanceAfter = 500_000L,
            ),
            com.example.data.CashTransaction(
                id = "3",
                dateKey = "2026-12-23",
                operator = CashOperator.AIRTEL.name,
                txType = TxType.DEPOT.name,
                amount = 5_000L,
                balanceAfter = 250_000L,
            ),
        )
        val bal = com.example.data.computeBalances(acc, txs, "2026-12-23")
        // Cash is negative (-2 785 000 Ar), but totalFloat is strictly MVola + Orange + Airtel
        assertEquals(-2_785_000L, bal.cash)
        assertEquals(2_393_461L, bal.totalFloat)
    }

    @Test
    fun verifyLicenseManagerKeyExtractionAndSignature() {
        val accountId = "CPF-9RSN-CS7N"
        val sig = com.example.data.LicenseManager.computeExpectedSignature(accountId, "1M", "20270112")
        val key = "CPF1-1M-20270112-$sig"
        val wrappedLink = "https://cashpointf.example/activate?key=$key"

        assertEquals(key, com.example.data.LicenseManager.extractLicenseKey(wrappedLink))

        val nowMs = 1_797_000_000_000L // ~Dec 2026
        val valid = com.example.data.LicenseManager.verifyAndBuildRecord("uid1", accountId, wrappedLink, nowMs)
        assertTrue(valid.isSuccess)
        val rec = valid.getOrThrow()
        assertEquals("1M", rec.planCode)
        assertFalse(rec.permanent)
        assertTrue(com.example.data.LicenseManager.computeStatus(rec, nowMs - 86_400_000L, nowMs) is com.example.data.LicenseStatus.Active)

        // Wrong account ID must fail signature check
        val wrongAccount = com.example.data.LicenseManager.verifyAndBuildRecord("uid1", "CPF-OTHER-1234", key, nowMs)
        assertTrue(wrongAccount.isFailure)

        // Lifetime license
        val permSig = com.example.data.LicenseManager.computeExpectedSignature(accountId, "LT", "PERM")
        val permKey = "CPF1-LT-PERM-$permSig"
        val permRes = com.example.data.LicenseManager.verifyAndBuildRecord("uid1", accountId, permKey, nowMs)
        assertTrue(permRes.isSuccess)
        assertTrue(permRes.getOrThrow().permanent)
    }

    @Test
    fun parseMvolaSpacedFraisRows149To151() {
        val row149 = "Vous avez credite AGRIFARM (0349859356) de 852 000 Ar le 23/12/26 a 08:18. Bonus: 917 Ar.Solde : 1 740 702 Ar. Frais: 3 200 Ar. Ref: 13171680270."
        val p149 = SmsParser.parse("MVola", row149)!!
        assertEquals(852_000L, p149.amount)
        assertEquals(917L, p149.commission)
        assertEquals(1_740_702L, p149.balanceAfter)
        assertEquals(3_200L, p149.frais)

        val row150 = "Vous avez credite MANITRA TANTELY ELISABETH (0388207847) de 92 900 Ar le 23/12/26 a 09:48. Bonus: 333 Ar.Solde : 1 643 461 Ar. Frais: 1 000 Ar. Ref: 13171680999."
        val p150 = SmsParser.parse("MVola", row150)!!
        assertEquals(92_900L, p150.amount)
        assertEquals(333L, p150.commission)
        assertEquals(1_643_461L, p150.balanceAfter)
        assertEquals(1_000L, p150.frais)

        val row151 = "Vous avez credite Falimanana (0383788646) de 143 400 Ar le 23/12/26 a 10:34. Bonus: 667 Ar.Solde : 1 498 828 Ar. Frais: 1 900 Ar. Ref: 13183705348."
        val p151 = SmsParser.parse("MVola", row151)!!
        assertEquals(143_400L, p151.amount)
        assertEquals(667L, p151.commission)
        assertEquals(1_498_828L, p151.balanceAfter)
        assertEquals(1_900L, p151.frais)

        // Ensure Commission with spaced thousands also parses completely
        val orangeSpacedComm = SmsParser.parse(
            "OrangeMoney",
            "Depot de 250 000 Ar pour KOTO (0321234567) reussi. Commission : 1 200.0 Ar. Nouveau solde: 1 500 000 Ar. Trans Id: CI261223.1000.A00001."
        )!!
        assertEquals(1_200L, orangeSpacedComm.commission)
        assertEquals(1_500_000L, orangeSpacedComm.balanceAfter)
    }

    @Test
    fun verifyTenDayTrialAndDeepLinkActivation() {
        val startMs = 1_797_000_000_000L
        val day5Ms = startMs + 5L * 86_400_000L
        val day11Ms = startMs + 11L * 86_400_000L

        val activeTrial = com.example.data.LicenseManager.computeStatus(null, startMs, day5Ms)
        assertTrue(activeTrial is com.example.data.LicenseStatus.TrialActive)

        val expiredTrial = com.example.data.LicenseManager.computeStatus(null, startMs, day11Ms)
        assertTrue(expiredTrial is com.example.data.LicenseStatus.TrialExpired)

        val accountId = "CPF-9RSN-CS7N"
        val sig = com.example.data.LicenseManager.computeExpectedSignature(accountId, "1M", "20270112")
        val key = "CPF1-1M-20270112-$sig"
        val deepLink = com.example.data.LicenseManager.buildActivationLink(key)
        assertEquals("cashpointf://activate?key=$key", deepLink)
        assertEquals(key, com.example.data.LicenseManager.extractLicenseKey(deepLink))
        assertTrue(com.example.data.LicenseManager.verifySignatureOnly(accountId, key))
        assertFalse(com.example.data.LicenseManager.verifySignatureOnly("CPF-BAD-0000", key))
    }

    @Test
    fun parseMvolaJeanFraisUnicodeSpacesAndSeparators() {
        val variants = listOf(
            "Vous avez credite jean (0348120511) de 325 000 Ar le 23/12/26 a 18:55. Bonus: 667 Ar. Solde : 1 200 000 Ar. Frais: 1 900 Ar. Ref: 13195814735.",
            "Vous avez credite jean (0348120511) de 325\u00A0000 Ar le 23/12/26 a 18:55. Bonus: 667 Ar. Solde : 1\u00A0200\u00A0000 Ar. Frais: 1\u00A0900\u00A0Ar. Ref: 13195814735.",
            "Vous avez credite jean (0348120511) de 325\u202F000 Ar le 23/12/26 a 18:55. Bonus: 667 Ar. Solde : 1\u202F200\u202F000 Ar. Frais: 1\u202F900\u202FAr. Ref: 13195814735.",
            "Vous avez credite jean (0348120511) de 325.000 Ar le 23/12/26 a 18:55. Bonus: 667 Ar. Solde : 1.200.000 Ar. Frais: 1.900 Ar. Ref: 13195814735.",
            "Vous avez credite jean (0348120511) de 325,000 Ar le 23/12/26 a 18:55. Bonus: 667 Ar. Solde : 1,200,000 Ar. Frais: 1,900 Ar. Ref: 13195814735.",
            "Vous avez credite jean (0348120511) de 325 000 Ar le 23/12/26 a 18:55. Bonus: 667 Ar. Solde : 1 200 000 Ar. Frais: 1 900Ar. Ref: 13195814735.",
            "Vous avez credite jean (0348120511) de 325 000 Ar le 23/12/26 a 18:55. Bonus: 667 Ar. Solde : 1 200 000 Ar. Frais: 1 900 Ar: Ref: 13195814735.",
        )
        for ((idx, sms) in variants.withIndex()) {
            val parsed = SmsParser.parse("MVola", sms)
            assertNotNull("Variant $idx failed to parse", parsed)
            parsed!!
            assertEquals("Variant $idx amount", 325_000L, parsed.amount)
            assertEquals("Variant $idx bonus", 667L, parsed.commission)
            assertEquals("Variant $idx frais", 1_900L, parsed.frais)
            assertEquals("Variant $idx balance", 1_200_000L, parsed.balanceAfter)
            assertEquals("Variant $idx ref", "13195814735", parsed.smsRef)
        }

        // Also check 1.000 dot-thousands vs 8.0 decimal
        val dotThousand = SmsParser.parse(
            "MVola",
            "Vous avez credite KOTO (0341112233) de 92.900 Ar le 23/12/26 a 09:48. Bonus: 333 Ar. Solde : 1.643.461 Ar. Frais: 1.000 Ar. Ref: 13171680998."
        )!!
        assertEquals(92_900L, dotThousand.amount)
        assertEquals(1_643_461L, dotThousand.balanceAfter)
        assertEquals(1_000L, dotThousand.frais)
    }

    @Test
    fun parseAndComputeBalances_1000SmsIsFast() {
        val sample = "Vous avez credite jean (0348120511) de 325 000 Ar le 23/12/26 a 18:55. Bonus: 667 Ar. Solde : 1 200 000 Ar. Frais: 1 900 Ar. Ref: 13195814"
        val start = System.nanoTime()
        val txs = (1..1000).map { i ->
            val p = SmsParser.parse("MVola", "$sample${i.toString().padStart(3, '0')}.")!!
            com.example.data.CashTransaction(
                id = "tx_$i",
                dateKey = p.dateKey,
                smsTime = p.smsTime,
                operator = p.operator.name,
                txType = p.txType.name,
                customerRef = p.customerRef,
                amount = p.amount,
                commission = p.commission,
                frais = p.frais,
                balanceAfter = p.balanceAfter,
                smsRef = p.smsRef,
            )
        }
        val bal = com.example.data.computeBalances(null, txs, "2026-12-23")
        val elapsedMs = (System.nanoTime() - start) / 1_000_000L
        assertEquals(1000, bal.todayCount)
        assertEquals(1_200_000L, bal.mvola)
        assertTrue("Expected 1000 SMS parse+balance under 5000ms, got ${elapsedMs}ms", elapsedMs < 5000L)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.replace("\\s".toRegex(), "")
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    @Test
    fun verifyEd25519Rfc8032VectorsAndPinnedKey() {
        // RFC 8032 Section 7.1 — Test Vector 1 (empty message)
        val pub1 = hexToBytes("d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a")
        val sig1 = hexToBytes(
            "e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e06522490155" +
                "5fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b"
        )
        assertTrue(com.example.data.Ed25519Verifier.verify(pub1, ByteArray(0), sig1))
        assertFalse(com.example.data.Ed25519Verifier.verify(pub1, byteArrayOf(0x01), sig1))

        // Tampered signature byte must fail
        val badSig1 = sig1.copyOf()
        badSig1[0] = (badSig1[0].toInt() xor 0x01).toByte()
        assertFalse(com.example.data.Ed25519Verifier.verify(pub1, ByteArray(0), badSig1))

        // RFC 8032 Section 7.1 — Test Vector 2 (message = 0x72)
        val pub2 = hexToBytes("3d4017c3e843895a92b70aa74d1b7ebc9c982ccf2ec4968cc0cd55f12af4660c")
        val sig2 = hexToBytes(
            "92a009a9f0d4cab8720e820b5f642540a2b27b5416503f8fb3762223ebdb69da" +
                "085ac1e43e15996e458f3613d0f11d8c387b2eaeb4302aeeb00d291612bb0c00"
        )
        assertTrue(com.example.data.Ed25519Verifier.verify(pub2, byteArrayOf(0x72), sig2))
        assertFalse(com.example.data.Ed25519Verifier.verify(pub2, byteArrayOf(0x73), sig2))

        // Pinned CPF Sign Ed25519 public key matches screenshot FP 8A92:7FF7:AB86:3429
        val pinnedPub = com.example.data.Ed25519Verifier.decodeBase64Url(
            com.example.data.LicenseManager.PINNED_ED25519_PUBLIC_KEY_B64
        )
        assertNotNull(pinnedPub)
        assertEquals(32, pinnedPub!!.size)
        assertTrue(com.example.data.Ed25519Verifier.isValidPublicKey(pinnedPub))
        assertEquals("8A92:7FF7:AB86:3429", com.example.data.Ed25519Verifier.sha256Fingerprint(pinnedPub))
    }

    @Test
    fun verifyCpfSignTokenExtractionAndJsonParsing() {
        val payloadB64 =
            "eyJhcHAiOiJDYXNoUG9pbnRGIiwiZGF5cyI6OTAsImVtYWlsIjoibWdmYW5vaGVyeUBnbWFpbC5jb20iLCJleHAiOjE4MDU4NjU3ODMsImlhdCI6MTc5ODA4OTc4MywiaWQiOiJDUEYtNjgwNzI5Iiwia2V5SWQiOiJnVVNzdU9LNDhjcWFGbGRVcC1ubHNaWUZ4SFFsT1lWN0hTRlhwRmwxLWhVIiwidiI6IjEuNSJ9"
        val dummySigB64 = "UEu5fe8D5y6QZfDQkVZ7IbpoKpXxcvek1sSU8BUVS_jKVsFhRKWsSQ72V79acE_carc7FPisbyvp5jAAAAAA"
        val token = "CPF1.$payloadB64.$dummySigB64"

        // Case-sensitive extraction must preserve exact Base64URL characters
        assertEquals(token, com.example.data.LicenseManager.extractLicenseKey(token))

        // Wrapped multi-line paste must collapse cleanly
        val wrapped = "CPF1." + payloadB64.chunked(40).joinToString("\n") + "." + dummySigB64.chunked(40).joinToString("\n")
        assertEquals(token, com.example.data.LicenseManager.extractLicenseKey(wrapped))

        // Unsigned/forged signature must ALWAYS be rejected
        assertFalse(com.example.data.LicenseManager.verifySignatureOnly("CPF-680729", token, "mgfanohery@gmail.com"))
        val rejectRes = com.example.data.LicenseManager.verifyAndBuildRecord(
            userId = "uid1",
            accountId = "CPF-680729",
            rawInput = token,
            nowMs = 1_798_090_000_000L,
            userEmail = "mgfanohery@gmail.com",
        )
        assertTrue(rejectRes.isFailure)

        // Flat JSON parser decodes exact payload fields
        val json = String(com.example.data.Ed25519Verifier.decodeBase64Url(payloadB64)!!, Charsets.UTF_8)
        val parsed = com.example.data.LicenseManager.parseFlatJsonObject(json)
        assertNotNull(parsed)
        assertEquals("CashPointF", parsed!!["app"])
        assertEquals("CPF-680729", parsed["id"])
        assertEquals("mgfanohery@gmail.com", parsed["email"])
        assertEquals(90L, parsed["days"])
        assertEquals(1805865783L, parsed["exp"])
        assertEquals(com.example.data.LicenseManager.PINNED_ED25519_PUBLIC_KEY_B64, parsed["keyId"])
    }

    @Test
    fun computePeriodReportOperatorFilterAndSummaries() {
        val day = "2026-12-24"
        val txs = listOf(
            com.example.data.CashTransaction(id = "1", dateKey = day, operator = "MVOLA", txType = "DEPOT", amount = 100_000L, commission = 500L, frais = 1_000L),
            com.example.data.CashTransaction(id = "2", dateKey = day, operator = "ORANGE", txType = "RETRAIT", amount = 50_000L, commission = 300L, frais = 0L),
            com.example.data.CashTransaction(id = "3", dateKey = day, operator = "AIRTEL", txType = "DEPOT", amount = 25_000L, commission = 200L, frais = 400L),
            com.example.data.CashTransaction(id = "4", dateKey = "2026-12-20", operator = "MVOLA", txType = "DEPOT", amount = 999_000L, commission = 9_000L, frais = 0L),
        )

        val all = com.example.data.computePeriodReport(txs, day, com.example.data.ReportPeriod.DAY, null)
        assertEquals(3, all.totalCount)
        assertEquals(175_000L, all.totalVolume)
        assertEquals(1_000L, all.totalCommission)
        assertEquals(1_400L, all.totalFrais)
        assertEquals(3, all.operatorSummaries.size)
        assertEquals(100_000L, all.operatorSummaries[0].volume) // MVOLA
        assertEquals(50_000L, all.operatorSummaries[1].volume)  // ORANGE
        assertEquals(25_000L, all.operatorSummaries[2].volume)  // AIRTEL

        val orangeOnly = com.example.data.computePeriodReport(txs, day, com.example.data.ReportPeriod.DAY, com.example.data.CashOperator.ORANGE)
        assertEquals(1, orangeOnly.totalCount)
        assertEquals(50_000L, orangeOnly.totalVolume)
        assertEquals(300L, orangeOnly.totalCommission)
        assertEquals(0L, orangeOnly.totalFrais)
        assertEquals(100_000L, orangeOnly.operatorSummaries[0].volume) // summary keeps all 3 ops
    }

    @Test
    fun transactionNoteSenderPhoneRoundTrip() {
        val inNote = com.example.data.buildTransactionNote(
            isTransfer = true,
            isTransferIn = true,
            senderPhone = "034 12 345 67",
            rawNote = "",
        )
        assertEquals("Afindra Miditra (azo) · Mandefa: 034 12 345 67", inNote)
        assertEquals("034 12 345 67", com.example.data.extractSenderPhone(inNote))
        assertEquals("Afindra Miditra (azo)", com.example.data.stripSenderPhone(inNote))

        val outNote = com.example.data.buildTransactionNote(
            isTransfer = true,
            isTransferIn = false,
            senderPhone = "033 16 027 33",
            rawNote = inNote.orEmpty(),
        )
        assertEquals("Afindra Mivoaka · Mandefa: 033 16 027 33", outNote)
        assertEquals("033 16 027 33", com.example.data.extractSenderPhone(outNote))
        assertEquals("Afindra Mivoaka", com.example.data.stripSenderPhone(outNote))

        // Long note stays within Firestore's 160-char rule limit
        val capped = com.example.data.buildTransactionNote(
            isTransfer = true,
            isTransferIn = false,
            senderPhone = "034 12 345 67",
            rawNote = "a".repeat(200),
        )
        assertTrue(capped != null && capped.length <= 160)
    }
}
