import { ApiRequestError, requestJson, russianErrorMessage } from "@/lib/request-json";

export { ApiRequestError };

const apiBase =
  (import.meta.env.VITE_API_BASE_URL as string | undefined)?.replace(/\/$/u, "") ?? "";

const localizedFetch = async (url: string, init: RequestInit) => {
  try {
    return await fetch(url, init);
  } catch (failure) {
    if (failure instanceof DOMException && failure.name === "AbortError") throw failure;
    throw new ApiRequestError(
      "NETWORK_ERROR",
      0,
      russianErrorMessage(failure instanceof Error ? failure.message : failure),
    );
  }
};

const readLocalizedJson = async <T>(response: Response, fallback: string): Promise<T> => {
  try {
    return (await response.json()) as T;
  } catch {
    throw new ApiRequestError("INVALID_RESPONSE", response.status, fallback);
  }
};

export type Role = "CUSTOMER" | "TECHNICIAN" | "ADMIN" | "PROCUREMENT" | "STAFF";
export type LoginPortal = Role | "STAFF";
export type StaffRole = Exclude<Role, "CUSTOMER"> | "ADMIN_ASSISTANT";
export type StaffPermission =
  | "repairs"
  | "inventory"
  | "customers"
  | "shop_orders"
  | "communications"
  | "content"
  | "reports"
  | "company_settings"
  | "staff_management";
export type StaffPermissionOption = {
  key: StaffPermission;
  label: string;
  description: string;
};
export type OrderArchiveView = "active" | "archived";
export type OrderScope = "personal" | "business";
export type RepairCatalogType = "SERVICE" | "SPARE_PART" | "PRODUCT";
export type RepairCatalogServiceCategory = "SOFTWARE";
export type RepairDeviceType = "COMPUTER" | "LAPTOP" | "MONOBLOCK";
export type StoredRepairDeviceType = RepairDeviceType | "PHONE" | "TABLET";
export type RepairEstimate = {
  id: string;
  orderId: string;
  version: number;
  kind: "INITIAL" | "ADDITIONAL";
  status: "PENDING" | "APPROVED" | "DECLINED" | "SUPERSEDED";
  diagnosis: string;
  itemsSnapshot: {
    catalogItemId: string;
    type: RepairCatalogType;
    name: string;
    quantity: number;
    unitPriceRub: number;
  }[];
  totalRub: number;
  customerResponseNote: string | null;
  responseMethod: "PHONE" | "CUSTOMER_PORTAL" | null;
  callReminderSentAt?: string | null;
  callHistory?: {
    outcome: "APPROVED" | "DECLINED" | "NO_ANSWER" | "CALLBACK_LATER";
    actorId: string;
    actorName: string;
    note: string | null;
    createdAt: string;
  }[];
  submittedAt: string;
  respondedAt: string | null;
  createdBy: { id: string; displayName: string } | null;
};

export type RepairWorkActLine = {
  lineId: string;
  orderItemId: string | null;
  catalogItemId: string | null;
  type: RepairCatalogType;
  name: string;
  quantity: number;
  unitPriceRub: number;
};

export type RepairWorkAct = {
  id: string;
  orderId: string;
  status: "DRAFT" | "PENDING" | "APPROVED";
  revision: number;
  itemsSnapshot: RepairWorkActLine[];
  approvedItemsSnapshot: RepairWorkActLine[] | null;
  removedItemsSnapshot: RepairWorkActLine[] | null;
  submittedAt: string | null;
  approvedAt: string | null;
  approvalMethod: "PHONE" | null;
  createdBy: { id: string; displayName: string } | null;
  approvedBy: { id: string; displayName: string } | null;
};

export type RepairOrderDeadlineChange = {
  id: string;
  previousExpectedAt: string | null;
  expectedCompletionAt: string | null;
  note: string | null;
  createdAt: string;
  actor: { id: string; displayName: string } | null;
};

export type User = {
  id: string;
  email: string | null;
  login?: string | null;
  displayName: string;
  avatarObjectId?: string | null;
  phoneNumber?: string | null;
  gender?: "MALE" | "FEMALE" | null;
  birthDate?: string | null;
  telegramLinked?: boolean;
  maxLinked?: boolean;
  maxAvailable?: boolean;
  role: Role;
  isAdminAssistant?: boolean;
  permissions?: StaffPermission[];
  mustChangePassword: boolean;
};

export type AndroidApkInfo = {
  state: "available" | "legacy" | "deleted" | "unavailable";
  fileName: string | null;
  sizeBytes: number | null;
  sha256?: string | null;
  versionCode: number | null;
  versionName: string | null;
  uploadedAt: string | null;
  pendingDeletionCount?: number;
};

export type WebUchetApkInfo = {
  state: "available" | "deleted" | "unavailable";
  fileName: string | null;
  sizeBytes: number | null;
  sha256: string | null;
  versionCode: number | null;
  versionName: string | null;
  uploadedAt: string | null;
  pendingDeletionCount: number;
};

export type WebUchetBackupItem = {
  id: string;
  sizeBytes: number;
  sha256: string;
  createdAt: string;
};

export type WebUchetBackupsInfo = {
  backups: WebUchetBackupItem[];
  pendingDeletionCount: number;
  retentionLimit: number;
};

export type SamuraiWorkspaceClientInteraction = {
  id: string;
  summary: string;
  happenedAt: string;
  nextAction: string;
  reminderAt: string | null;
};

export type SamuraiWorkspaceClientRenewal = {
  id: string;
  serviceName: string;
  dueAt: string;
  priceKopecks: string;
  intervalMonths: number | null;
  notes: string;
};

export type SamuraiWorkspaceClientContact = {
  id: string;
  name: string;
  phone: string;
};

export type SamuraiWorkspaceReminderRepeatRule = "NONE" | "DAILY" | "WEEKLY" | "MONTHLY";

export type SamuraiWorkspaceReminder = {
  id: string;
  title: string;
  dueAt: string;
  repeatAnchorAt: string;
  repeatRule: SamuraiWorkspaceReminderRepeatRule;
  createdAt: string;
  updatedAt: string;
};

export type SamuraiWorkspaceClientDetails = {
  pipelineStage: "NEW" | "CONTACT" | "ESTIMATE_SENT" | "IN_PROGRESS" | "COMPLETED";
  notes: string;
  interactions: SamuraiWorkspaceClientInteraction[];
  renewals: SamuraiWorkspaceClientRenewal[];
  contacts: SamuraiWorkspaceClientContact[];
};

export type SamuraiWorkspaceProjectPayment = {
  id: string;
  amountKopecks: string;
  kind: "ADVANCE" | "PARTIAL" | "FINAL";
  paidAt: string;
  note: string;
};

export type SamuraiWorkspaceProjectExpense = {
  id: string;
  title: string;
  amountKopecks: string;
  spentAt: string;
};

export type SamuraiWorkspaceProjectTask = {
  id: string;
  title: string;
  completed: boolean;
  createdAt: string;
};

export type SamuraiWorkspaceProjectLink = { id: string; title: string; url: string };

export type SamuraiWorkspaceProjectTimeEntry = {
  id: string;
  startedAt: string;
  endedAt: string | null;
  note: string;
};

export type SamuraiWorkspaceEstimateItem = {
  id: string;
  title: string;
  amountKopecks: string;
};

export type SamuraiWorkspaceProjectDetails = {
  payments: SamuraiWorkspaceProjectPayment[];
  expenses: SamuraiWorkspaceProjectExpense[];
  tasks: SamuraiWorkspaceProjectTask[];
  links: SamuraiWorkspaceProjectLink[];
  timeEntries: SamuraiWorkspaceProjectTimeEntry[];
  estimateItems: SamuraiWorkspaceEstimateItem[];
};

export type SamuraiWorkspaceClient = {
  id: string;
  name: string;
  phone: string;
  website: string;
  address: string;
  createdAt: string;
  updatedAt: string;
  revision: number;
  details: SamuraiWorkspaceClientDetails;
  detailsRevision: number;
};

export type SamuraiWorkspaceProject = {
  id: string;
  clientId: string;
  clientName?: string;
  title: string;
  totalKopecks: string;
  status: "ACCEPTED" | "REVISION" | "COMPLETED";
  createdAt: string;
  deadlineAt: string | null;
  nextAction: string;
  nextActionAt: string | null;
  notes: string;
  plannedMinutes: number;
  estimateStage: "DRAFT" | "SENT" | "APPROVED" | "INVOICE_SENT";
  websiteMonitoringEnabled: boolean;
  updatedAt: string;
  revision: number;
  details: SamuraiWorkspaceProjectDetails;
  detailsRevision: number;
};

export type SamuraiWorkspaceSnapshot = {
  clients: SamuraiWorkspaceClient[];
  projects: SamuraiWorkspaceProject[];
};

export type SamuraiSyncDevice = {
  id: string;
  name: string;
  createdAt: string;
  lastSyncAt: string | null;
  revokedAt: string | null;
};

export type ProductAnalyticsMetricCounts = {
  LOGIN: number;
  REGISTRATION: number;
  APP_DOWNLOAD: number;
};

export type AdminProductAnalytics = {
  range: { days: number; from: string; to: string };
  totals: ProductAnalyticsMetricCounts;
  channels: Record<"WEB" | "ANDROID" | "MAX" | "OTHER", ProductAnalyticsMetricCounts>;
  daily: Array<{ day: string } & ProductAnalyticsMetricCounts>;
};

export type SeasonalSeason = "SPRING" | "SUMMER" | "AUTUMN" | "WINTER";
export type SeasonalSeasonChoice = SeasonalSeason | "NONE";

export type SeasonalThemeState = {
  activeSeason: SeasonalSeasonChoice;
  activatedAt: string | null;
};

export type AuthResponse = {
  accessToken: string;
  expiresAt: string;
  accountCreated?: boolean;
  referralApplied?: boolean;
  user: User;
};

export type MaxLoginStart = {
  url: string;
  pollToken: string;
  expiresAt: string;
};

export type MaxLoginPoll =
  | { status: "pending" | "awaiting_contact"; expiresAt: string }
  | { status: "failed" | "expired"; message: string }
  | {
      status: "completed";
      accessToken: string;
      expiresAt: string;
      accountCreated?: boolean;
      referralApplied?: boolean;
      user: User;
    };

export type RepairOrder = {
  id: string;
  serviceNumber: string;
  businessProfileId?: string | null;
  businessProfile?: { id: string; companyName: string } | null;
  deviceType: string;
  deviceBrand?: string | null;
  deviceModel?: string | null;
  deviceSerialNumber?: string | null;
  customerDeviceId?: string | null;
  priority?: "NORMAL" | "URGENT";
  problem: string;
  address: string;
  repairLocation?: RepairLocation | null;
  visitScenarioVersion?: number;
  visitIsWithinCity?: boolean | null;
  visitCustomerDistanceKm?: number | null;
  visitVerifiedDistanceKm?: number | null;
  visitDistanceVerifiedAt?: string | null;
  diagnosisFeeRub?: number;
  visitFeeRub?: number;
  visitPickupAgreedAt?: string | null;
  visitPickupApprovalMethod?: "PHONE" | null;
  technicianRepairCompletedAt?: string | null;
  onsiteRepairCompletedAt?: string | null;
  onsiteApprovalMethod?: "PHONE" | null;
  contactPhone: string | null;
  city: string | null;
  street: string | null;
  house: string | null;
  apartment: string | null;
  entrance: string | null;
  hasBarrier: boolean;
  floor: string | null;
  additionalPhone: string | null;
  additionalInfo: string | null;
  status: string;
  archivedAt: string | null;
  preferredAt: string | null;
  confirmedAppointmentAt?: string | null;
  pickupRequestedAt?: string | null;
  pickupConfirmedAt?: string | null;
  partsWaitDescription?: string | null;
  partsExpectedAt?: string | null;
  partsReceivedAt?: string | null;
  expectedCompletionAt: string | null;
  deadlineChanges?: RepairOrderDeadlineChange[];
  diagnosisCompletedAt?: string | null;
  redeemBonuses: boolean;
  bonusDiscountRub: number;
  createdAt: string;
  reviewRequestedAt?: string | null;
  statusEvents?: {
    from: string | null;
    to: string;
    note: string | null;
    createdAt: string;
    actor: { id: string; displayName: string; role: Role } | null;
  }[];
  photos?: {
    id: string;
    objectId: string;
    createdAt: string;
    createdBy: { displayName: string } | null;
  }[];
  items: {
    id: string;
    catalogItemId?: string | null;
    type: RepairCatalogType;
    name: string;
    quantity: number;
    unitPriceRub: number;
  }[];
  estimates?: RepairEstimate[];
  completionChecklist?: { orderItemId: string; completed: boolean }[] | null;
  completionChecklistUpdatedAt?: string | null;
  deliveryChecklist?: RepairDeliveryChecklist | null;
  deliveryChecklistUpdatedAt?: string | null;
  workActRequired?: boolean;
  workAct?: RepairWorkAct | null;
  review?: { id: string } | null;
  receipt?: RepairReceipt | null;
  intake?: RepairOrderIntake | null;
  warranty?: RepairWarranty | null;
  warrantyOriginOrder?: { id: string; serviceNumber: string } | null;
  assignedTechnicianId?: string | null;
  assignedTechnician?: {
    id: string;
    displayName: string;
    phoneNumber?: string | null;
    avatarObjectId?: string | null;
  } | null;
  customer?: {
    id: string;
    displayName: string;
    email: string | null;
    phoneNumber?: string | null;
    avatarObjectId?: string | null;
  };
};

export type RepairLocation = "CUSTOMER_ADDRESS" | "SERVICE_CENTER";

export type RepairReviewRequestResult = {
  reviewRequestedAt: string;
  alreadyRequested: boolean;
  notificationSent: boolean | null;
};

export type CustomerDevice = {
  id: string;
  deviceType: string;
  nickname: string | null;
  brand: string | null;
  model: string | null;
  serialNumber: string | null;
  nextMaintenanceAt: string | null;
  maintenanceNote: string | null;
  repairOrders?: {
    id: string;
    serviceNumber: string;
    deviceType: string;
    problem: string;
    status: string;
    createdAt: string;
    warranty: { warrantyNumber: string; expiresAt: string } | null;
    warrantyOriginOrder?: { id: string; serviceNumber: string } | null;
    receipt: { receiptNumber: string; issuedAt: string } | null;
  }[];
};

export type CustomerBusinessProfile = {
  id: string;
  companyName: string;
  createdAt: string;
  updatedAt: string;
};

export type OperationsDashboard = {
  periodDays: number;
  activeOrders: number;
  overdueOrders: number;
  newOrders: number;
  completedOrders: number;
  averageRepairMinutes: number | null;
  collectedRub: number;
  popularWorks: { name: string; completedQuantity: number }[];
};

export type ProcurementItem = {
  id: string;
  type: RepairCatalogType;
  name: string;
  stockQuantity: number;
  minimumStockQuantity: number;
  unitPriceRub: number;
  recommendedPurchase: number;
  activeEstimateQuantity: number;
};

export type ScheduledRepairOrder = Pick<
  RepairOrder,
  | "id"
  | "serviceNumber"
  | "deviceType"
  | "deviceBrand"
  | "deviceModel"
  | "problem"
  | "preferredAt"
  | "expectedCompletionAt"
  | "status"
  | "priority"
> & {
  city: string | null;
  street: string | null;
  house: string | null;
  customer: { displayName: string };
  assignedTechnician: { id: string; displayName: string } | null;
};

export type RepairOrderChatMessage = {
  id: string;
  chatId: string;
  senderId: string | null;
  content: string;
  imageObjectId: string | null;
  createdAt: string;
  sender: { id: string; displayName: string; role: Role } | null;
};

export type RepairOrderChat = {
  id: string | null;
  orderId: string;
  adminRequestedAt: string | null;
  adminRequestedBy: { id: string; displayName: string } | null;
  adminJoinedAt: string | null;
  joinedBy: { id: string; displayName: string } | null;
  messages: RepairOrderChatMessage[];
};

export type AdminRepairChatNotifications = {
  totalUnread: number;
  chats: {
    orderId: string;
    serviceNumber: string;
    customerName: string;
    lastMessageId: string;
    lastMessageAt: string;
    senderName: string;
    preview: string;
  }[];
};

export type SupportChatMessage = {
  id: string;
  senderId: string | null;
  content: string;
  createdAt: string;
  sender: { id: string; displayName: string; role: Role } | null;
};

export type SupportChat = {
  id: string | null;
  customerId: string;
  customer: {
    id: string;
    displayName: string;
    email: string | null;
    phoneNumber: string | null;
  };
  messages: SupportChatMessage[];
};

export type SupportChatInboxItem = {
  id: string;
  customer: { id: string; displayName: string; email: string | null };
  updatedAt: string;
  messages: Array<{
    id: string;
    senderId: string;
    content: string;
    createdAt: string;
    sender: { displayName: string; role: Role } | null;
  }>;
};

export type CustomerFeedbackType = "COMPLAINT" | "SUGGESTION";
export type CustomerFeedbackStatus = "NEW" | "IN_PROGRESS" | "RESOLVED";

export type CustomerFeedbackSubmission = {
  id: string;
  type: CustomerFeedbackType;
  content: string;
  status: CustomerFeedbackStatus;
  createdAt: string;
};

export type CustomerFeedback = CustomerFeedbackSubmission & {
  updatedAt: string;
  customer: {
    id: string;
    displayName: string;
    email: string | null;
    phoneNumber: string | null;
  };
};

export type RepairIntakeChecklist = {
  devicePowersOn: boolean | null;
  screenDamage: boolean | null;
  caseDamage: boolean | null;
  moistureSigns: boolean | null;
  chargerIncluded: boolean | null;
  powerCableIncluded: boolean | null;
  carryingCaseIncluded: boolean | null;
  otherAccessoriesIncluded: boolean | null;
};

export type RepairDeliveryChecklist = {
  devicePowersOn: boolean | null;
  basicFunctionsChecked: boolean | null;
  accessoriesMatched: boolean | null;
  appearanceReviewed: boolean | null;
  warrantyCardIssued: boolean | null;
};

export type RepairOrderIntake = {
  id: string;
  orderId: string;
  conditionSummary: string;
  intakeMediaObjectId: string | null;
  intakeMediaType: "IMAGE" | "VIDEO" | null;
  frontCondition?: string;
  frontPhotoObjectId?: string | null;
  backCondition?: string;
  backPhotoObjectId?: string | null;
  leftCondition?: string;
  leftPhotoObjectId?: string | null;
  rightCondition?: string;
  rightPhotoObjectId?: string | null;
  serialNumber: string | null;
  includedAccessories: string;
  intakeNotes: string;
  checklist?: RepairIntakeChecklist | null;
  createdAt: string;
  updatedAt: string;
};

export type RepairWarranty = {
  id: string;
  orderId: string;
  warrantyNumber: string;
  customerName: string;
  deviceType: string;
  repairSummary: string;
  warrantyDays: number;
  terms: string;
  issuedAt: string;
  expiresAt: string;
};

export type StaffMember = {
  id: string;
  displayName: string;
  email: string;
  login?: string | null;
  salaryRatePercent: number;
  active: boolean;
  terminatedAt?: string | null;
  role: string;
  isAdminAssistant?: boolean;
  permissions?: StaffPermission[];
};

export type TechnicianProfile = {
  userId: string;
  homeAddress?: string;
  experienceYears: number | null;
  bio: string;
  certificates: string[];
  user: {
    id: string;
    displayName: string;
    avatarObjectId: string | null;
    phoneNumber?: string | null;
  };
  completedOrders: number;
  rating: number | null;
  reviews: {
    id: string;
    rating: number;
    comment: string;
    createdAt: string;
    customer: { displayName: string };
    order: { deviceType: string };
  }[];
  works: { id: string; objectId: string; deviceType: string }[];
};

export type RepairReceipt = {
  id: string;
  receiptNumber: string;
  serviceNumber: string;
  customerName: string;
  customerPhone: string | null;
  issuedAt: string;
  totalRub: number;
  bonusDiscountRub: number;
  paymentStatus: "PENDING" | "PAID";
  paymentMethod: "CASH" | "CARD_TERMINAL" | "BANK_TRANSFER" | "OTHER" | null;
  paidAt: string | null;
  itemsSnapshot: { name: string; quantity: number; unitPriceRub: number; totalRub: number }[];
};

export type ReceiptDraft = {
  itemQuantities: { itemId: string; quantity: number }[];
  freeSaleItems: {
    type: RepairCatalogType;
    name: string;
    quantity: number;
    unitPriceRub: number;
  }[];
};

export type NewsArticleKind = "NEWS" | "WORK_STORY";

export type NewsArticle = {
  id: string;
  title: string;
  content: string;
  kind: NewsArticleKind;
  isPublished: boolean;
  publishedAt: string | null;
  startsAt: string | null;
  endsAt: string | null;
  isFeatured: boolean;
  imageObjectId?: string | null;
  videoObjectId?: string | null;
};

export type PublicWorkStory = {
  id: string;
  title: string;
  content: string;
  isFeatured: boolean;
  publishedAt: string | null;
  hasImage: boolean;
};

export type PersonalBirthdayGreeting = {
  title: string;
  content: string;
  startsAt: string;
  endsAt: string;
};

export type TechnologyFact = {
  id: string;
  title: string;
  content: string;
  sourceName: string;
  sourceUrl: string;
  updatedAt: string;
  nextUpdateAt: string;
};

export type RepairCatalogItem = {
  id: string;
  type: RepairCatalogType;
  name: string;
  description: string | null;
  serviceCategory: RepairCatalogServiceCategory | null;
  deviceTypes: RepairDeviceType[];
  imageObjectIds: string[];
  unitPriceRub: number;
  stockQuantity: number | null;
  minimumStockQuantity: number | null;
  active: boolean;
};

export type ShopProductAvailability = "IN_STOCK" | "OUT_OF_STOCK" | "ADMIN_CONFIRMATION_REQUIRED";

export type ShopProduct = {
  id: string;
  name: string;
  description: string | null;
  imageObjectIds: string[];
  unitPriceRub: number;
  availability: ShopProductAvailability;
};

export type ShopOrderStatus = "PENDING" | "CONFIRMED" | "COMPLETED" | "CANCELLED";

export type ShopOrderItem = {
  id: string;
  catalogItemId: string | null;
  craftItemId: string | null;
  name: string;
  quantity: number;
  unitPriceRub: number;
  stockDeducted: boolean;
};

export type ShopOrder = {
  id: string;
  status: ShopOrderStatus;
  customerNote: string | null;
  deliveryMethod: "PICKUP" | "COURIER";
  deliveryArea: "MOSCOW" | "MOSCOW_REGION" | null;
  deliveryCity: string | null;
  deliveryAddress: string | null;
  deliveryRequestNote: string | null;
  deliveryFeeRub: number | null;
  deliveryWindow: string | null;
  deliveryOfferAcceptedAt: string | null;
  totalRub: number;
  confirmedAt: string | null;
  completedAt: string | null;
  cancelledAt: string | null;
  createdAt: string;
  items: ShopOrderItem[];
  customer?: {
    id: string;
    displayName: string;
    email: string | null;
    phoneNumber: string | null;
  };
};

export type CustomerServicePrice = Omit<
  Pick<RepairCatalogItem, "id" | "name" | "unitPriceRub" | "deviceTypes" | "serviceCategory">,
  "deviceTypes"
> & { deviceTypes: StoredRepairDeviceType[] };

export type PublicService = Omit<
  Pick<RepairCatalogItem, "id" | "name" | "deviceTypes" | "serviceCategory">,
  "deviceTypes"
> & { deviceTypes: StoredRepairDeviceType[] };

export type AdminCustomer = {
  id: string;
  email: string | null;
  login?: string | null;
  maxLinked?: boolean;
  displayName: string;
  phoneNumber: string | null;
  active: boolean;
  createdAt: string;
};

export type AdminCustomerPage = {
  customers: AdminCustomer[];
  pagination: { page: number; totalPages: number; totalItems: number };
};

export type NewAdminCustomer = {
  customer: AdminCustomer;
  temporaryPassword?: string | null;
};

export type Review = {
  id: string;
  rating: number;
  comment: string;
  createdAt: string;
  customer?: { displayName: string };
  order: { deviceType: string; problem: string };
  isPublished: boolean;
  imageObjectId?: string | null;
  clientPhotoObjectId?: string | null;
  clientPhotoConsentAt?: string | null;
  workPhotoObjectId?: string | null;
};

export type PublicReview = {
  id: string;
  rating: number;
  comment: string;
  createdAt: string;
  customer: { displayName: string };
  order: { deviceType: string };
  hasClientPhoto: boolean;
  hasWorkPhoto: boolean;
};

export type ReviewShowcaseImageKind = "client" | "work";

export type CraftItem = {
  id: string;
  title: string;
  description: string;
  priceRub: number;
  imageObjectId: string | null;
  imageObjectIds: string[];
  stockQuantity: number;
  isPublished: boolean;
  customOrderAvailable: boolean;
  updatedAt?: string;
};

export type CraftOrder = {
  id: string;
  itemTitleSnapshot: string;
  unitPriceRubSnapshot: number;
  quotedPriceRub: number | null;
  quantity: number;
  note: string;
  isCustomOrder: boolean;
  serviceNumber: string | null;
  redeemBonuses: boolean;
  bonusDiscountRub: number;
  status: "REQUESTED" | "ACCEPTED" | "IN_PROGRESS" | "COMPLETED" | "CANCELLED";
  createdAt: string;
  assignedTechnicianId: string | null;
  assignedTechnician?: { id: string; displayName: string; salaryRatePercent?: number } | null;
  receipt?: CraftOrderReceipt | null;
  salaryEntry?: { serviceTotalRub: number; salaryRub: number; ratePercent: number } | null;
  customer?: { id: string; displayName: string; email: string; phoneNumber: string | null };
};

export type CraftOrderReceipt = {
  id: string;
  receiptNumber: string;
  serviceNumber: string;
  totalRub: number;
  bonusDiscountRub: number;
  paymentStatus: "PENDING" | "PAID";
  paymentMethod: "CASH" | "CARD_TERMINAL" | "BANK_TRANSFER" | "OTHER" | null;
  paidAt: string | null;
  issuedAt: string;
  itemsSnapshot: { name: string; quantity: number; unitPriceRub: number; totalRub: number }[];
};

export type CraftOrderChatMessage = {
  id: string;
  craftOrderId: string;
  senderId: string | null;
  content: string;
  imageObjectId: string | null;
  createdAt: string;
  sender: { id: string; displayName: string; role: Role } | null;
};

export type CraftOrderChat = {
  id: string;
  craftOrderId: string;
  messages: CraftOrderChatMessage[];
};

export type LoyaltyTransaction = {
  id: string;
  type: "EARN" | "REDEEM" | "MANUAL_ADJUSTMENT" | "GAME_REWARD" | "REFERRAL_REWARD";
  points: number;
  reason: string;
  createdAt: string;
  order?: { serviceNumber: string } | null;
};
export type ReferralProgram = {
  referralCode: string;
  codes?: Array<{
    id: string;
    slot: number;
    code: string;
    issuedAt: string;
    expiresAt: string;
    status: "AVAILABLE" | "EXPIRED" | "USED" | "PENDING" | "REWARDED";
  }>;
  codeCount?: number;
  validityMonths?: number;
  rewardPoints?: number;
  totalInvites: number;
  pendingCount: number;
  rewardedCount: number;
  referrals: Array<{
    id: string;
    status: "PENDING" | "REWARDED";
    createdAt: string;
    rewardedAt: string | null;
  }>;
};
export type LoyaltyCustomer = {
  customer: { id: string; displayName: string; email: string | null };
  balance: number;
  transactions: LoyaltyTransaction[];
};

export type SalaryPeriodName = "day" | "week" | "month";
export type SalarySummary = {
  ratePercent: number | null;
  timeZone: string;
  generatedAt: string;
  ranges: Record<SalaryPeriodName, { startsAt: string; endsAt: string }>;
  totals: Record<SalaryPeriodName, number>;
  technicians: Array<{
    id: string;
    displayName: string;
    salaryRatePercent: number;
    amounts: Record<SalaryPeriodName, number>;
  }>;
};

export type MonthlySalaryReportDeliveryCounts = Record<
  "PENDING" | "PROCESSING" | "SENDING" | "SENT" | "FAILED" | "UNKNOWN" | "SKIPPED",
  number
>;

export type MonthlySalaryReport = {
  id: string;
  periodStart: string;
  periodEnd: string;
  fileName: string;
  workCount: number;
  technicianCount: number;
  totalSalaryRub: number;
  taxRub: number;
  advanceRub: number;
  deductionRub: number;
  netPayRub: number;
  generatedAt: string;
  deliveryCounts: MonthlySalaryReportDeliveryCounts;
};

export type TechnicianPayrollAdjustmentType = "TAX" | "ADVANCE" | "DEDUCTION";

export type MonthlySalaryReportSettlement = {
  technicianId: string | null;
  technicianName: string;
  workCount: number;
  serviceTotalRub: number;
  visitFeesRub: number;
  salaryRub: number;
  taxRub: number;
  advanceRub: number;
  deductionRub: number;
  netPayRub: number;
};

export type MonthlySalaryReportAdjustment = {
  id: string;
  technicianId: string | null;
  technicianName: string;
  type: TechnicianPayrollAdjustmentType;
  amountRub: number;
  description: string;
  occurredAt: string;
  createdByName: string;
  voidedAt: string | null;
  voidedByName: string | null;
  voidReason: string | null;
};

export type MonthlySalaryReportAdjustments = {
  settlements: MonthlySalaryReportSettlement[];
  totals: {
    salaryRub: number;
    taxRub: number;
    advanceRub: number;
    deductionRub: number;
    netPayRub: number;
  };
  adjustments: MonthlySalaryReportAdjustment[];
};

export type SiteBanner = {
  id: string;
  title: string;
  content: string;
  imageObjectId: string | null;
  videoObjectId: string | null;
  targetUrl: string | null;
  startsAt: string | null;
  endsAt: string | null;
  isActive: boolean;
  placements: ("HOME" | "NEWS" | "SERVICE" | "CRAFTS" | "ABOUT" | "LOYALTY")[];
};

export type CustomerOfferType = "PROMOTION" | "GIVEAWAY";

export type CustomerOfferReward = {
  prize: string | null;
  bonusPoints: number;
};

export type CustomerOfferWinner = CustomerOfferReward & {
  place: number;
  displayName: string;
  customerId?: string;
};

export type CustomerOffer = {
  id: string;
  type: CustomerOfferType;
  title: string;
  content: string;
  firstPlacePrize: string | null;
  firstPlacePrizeImageId: string | null;
  firstPlacePoints: number;
  secondPlacePrize: string | null;
  secondPlacePrizeImageId: string | null;
  secondPlacePoints: number;
  thirdPlacePrize: string | null;
  thirdPlacePrizeImageId: string | null;
  thirdPlacePoints: number;
  isPublished: boolean;
  startsAt: string;
  endsAt: string;
  drawnAt: string | null;
  resultsPublishedAt: string | null;
  createdAt: string;
  participantCount: number;
  myParticipation: {
    id: string;
    joinedAt: string;
    place: number | null;
  } | null;
  winners: CustomerOfferWinner[];
};

export type PublicCustomerOffer = Pick<
  CustomerOffer,
  | "id"
  | "type"
  | "title"
  | "content"
  | "firstPlacePrize"
  | "firstPlacePrizeImageId"
  | "firstPlacePoints"
  | "secondPlacePrize"
  | "secondPlacePrizeImageId"
  | "secondPlacePoints"
  | "thirdPlacePrize"
  | "thirdPlacePrizeImageId"
  | "thirdPlacePoints"
  | "startsAt"
  | "endsAt"
>;

export type PublicCompletedCustomerOffer = {
  id: string;
  type: CustomerOfferType;
  title: string;
  endsAt: string;
  resultsPublishedAt: string;
  winners: Array<CustomerOfferWinner & { prizeImageId: string | null }>;
};

export type AdminCustomerOffer = Omit<CustomerOffer, "myParticipation">;

export type CreateCustomerOfferInput = {
  type: CustomerOfferType;
  title: string;
  content: string;
  firstPlacePrize: string | null;
  firstPlacePoints: number;
  secondPlacePrize: string | null;
  secondPlacePoints: number;
  thirdPlacePrize: string | null;
  thirdPlacePoints: number;
  startsAt: string;
  endsAt: string;
  isPublished: boolean;
};

export type CompanyInfo = {
  name: string;
  description: string;
  history: string;
  services: string[];
  phone: string;
  email: string;
  address: string;
  hours: string;
  socials: { label: string; url: string }[];
  requisites: string;
  mediaUrls: string[];
};

export type RepairOrderIntakeSettings = {
  acceptingNewOrders: boolean;
};

export type ClosureAnnouncementSettings = {
  enabled: boolean;
  title: string;
  message: string;
  startDate: string;
  endDate: string;
  reopenTime: string;
  phoneNumber: string;
};

export type FlowingFirePalette = "EMBER" | "CYAN" | "VIOLET" | "ROSE" | "EMERALD" | "GOLD";

export type FlowingFireEffectSettings = {
  enabled: boolean;
  palette: FlowingFirePalette;
};

export type FlowingFireSettings = {
  closure: FlowingFireEffectSettings;
  giveaway: FlowingFireEffectSettings;
};

export type CatalogVisibilitySettings = {
  servicesVisible: boolean;
  productsVisible: boolean;
};

export const apiRequest = <T>(path: string, token?: string | null, init: RequestInit = {}) => {
  const headers = new Headers(init.headers);
  if (token) headers.set("Authorization", `Bearer ${token}`);
  if (init.body && !headers.has("Content-Type")) headers.set("Content-Type", "application/json");
  return requestJson<T>(`${apiBase}${path}`, { ...init, headers });
};

export const loginRequest = (email: string, password: string, portal: LoginPortal) =>
  apiRequest<AuthResponse>("/auth/login", null, {
    method: "POST",
    body: JSON.stringify({ email, password, portal }),
  });

export const maxLoginConfigRequest = () =>
  apiRequest<{ available: boolean }>("/auth/max/config", null);

export const startMaxLoginRequest = (
  referralCode?: string,
  expectedRole: LoginPortal = "CUSTOMER",
) => {
  const normalizedReferralCode = referralCode?.trim().toUpperCase();
  return apiRequest<MaxLoginStart>("/auth/max/login", null, {
    method: "POST",
    body: JSON.stringify({
      expectedRole,
      ...(normalizedReferralCode ? { referralCode: normalizedReferralCode } : {}),
    }),
  });
};

export const pollMaxLoginRequest = (pollToken: string) =>
  apiRequest<MaxLoginPoll>("/auth/max/login/poll", null, {
    method: "POST",
    body: JSON.stringify({ pollToken }),
  });

export const requestPasswordReset = (identifier: string) =>
  apiRequest<{ message: string }>("/auth/password-reset/request", null, {
    method: "POST",
    body: JSON.stringify({ identifier }),
  });

export const confirmPasswordReset = (token: string, newPassword: string) =>
  apiRequest<{ message: string }>("/auth/password-reset/confirm", null, {
    method: "POST",
    body: JSON.stringify({ token, newPassword }),
  });

export const confirmPasswordResetWithCode = (
  identifier: string,
  code: string,
  newPassword: string,
) =>
  apiRequest<{ message: string }>("/auth/password-reset/confirm", null, {
    method: "POST",
    body: JSON.stringify({ identifier, code, newPassword }),
  });

export const registerRequest = (
  displayName: string,
  email: string,
  phoneNumber: string,
  password: string,
  referralCode?: string,
  consent?: {
    readonly privacyPolicyVersion: string;
    readonly personalDataConsentVersion: string;
    readonly distributionConsentVersion: string;
    readonly source: "WEB" | "ANDROID" | "IOS";
  },
) =>
  apiRequest<AuthResponse>("/auth/register", null, {
    method: "POST",
    body: JSON.stringify({
      displayName,
      email,
      phoneNumber: phoneNumber.trim(),
      password,
      referralCode: referralCode?.trim() || undefined,
      ...(consent ? { consent } : {}),
    }),
  });

export const getOrders = (
  token: string,
  signal?: AbortSignal,
  archive?: OrderArchiveView,
  scope?: OrderScope,
) => {
  const query = new URLSearchParams();
  if (archive) query.set("archive", archive);
  if (scope) query.set("scope", scope);
  const queryString = query.toString();
  return apiRequest<{ orders: RepairOrder[] }>(
    `/orders${queryString ? `?${queryString}` : ""}`,
    token,
    { signal },
  );
};

export const getCustomerBusinessProfile = (token: string, signal?: AbortSignal) =>
  apiRequest<{ profile: CustomerBusinessProfile | null }>("/customer/business-profile", token, {
    signal,
  });

export const saveCustomerBusinessProfile = (token: string, companyName: string) =>
  apiRequest<{ profile: CustomerBusinessProfile }>("/customer/business-profile", token, {
    method: "PUT",
    body: JSON.stringify({ companyName }),
  });

export const getCustomerDevices = (token: string, signal?: AbortSignal, scope?: OrderScope) => {
  const query = scope ? `?scope=${scope}` : "";
  return apiRequest<{ devices: CustomerDevice[] }>(`/customer/devices${query}`, token, { signal });
};

export type CustomerDeviceInput = Pick<CustomerDevice, "deviceType"> &
  Partial<
    Pick<
      CustomerDevice,
      "nickname" | "brand" | "model" | "serialNumber" | "nextMaintenanceAt" | "maintenanceNote"
    >
  > & { scope?: OrderScope };

export const createCustomerDevice = (token: string, input: CustomerDeviceInput) =>
  apiRequest<{ device: CustomerDevice }>("/customer/devices", token, {
    method: "POST",
    body: JSON.stringify(input),
  });

export const updateCustomerDevice = (
  token: string,
  deviceId: string,
  input: Partial<CustomerDeviceInput>,
  scope?: OrderScope,
) =>
  apiRequest<{ device: CustomerDevice }>(
    `/customer/devices/${deviceId}${scope ? `?scope=${scope}` : ""}`,
    token,
    { method: "PATCH", body: JSON.stringify(input) },
  );

export const deleteCustomerDevice = (token: string, deviceId: string, scope?: OrderScope) =>
  apiRequest<void>(`/customer/devices/${deviceId}${scope ? `?scope=${scope}` : ""}`, token, {
    method: "DELETE",
  });

export const createWarrantyClaim = (token: string, originalOrderId: string, problem: string) =>
  apiRequest<{ order: RepairOrder }>(`/orders/${originalOrderId}/warranty-claims`, token, {
    method: "POST",
    body: JSON.stringify({ problem }),
  });

export const getAdminRepairOrder = (token: string, orderId: string, signal?: AbortSignal) =>
  apiRequest<{ order: RepairOrder }>(`/admin/orders/${orderId}`, token, { signal });

export const getOperationsDashboard = (token: string, signal?: AbortSignal) =>
  apiRequest<OperationsDashboard>("/admin/operations/dashboard", token, { signal });

export const getProcurementList = (token: string, signal?: AbortSignal) =>
  apiRequest<{ items: ProcurementItem[] }>("/admin/operations/procurement", token, {
    signal,
  });

export const getRepairSchedule = (token: string, from: string, to: string, signal?: AbortSignal) =>
  apiRequest<{ orders: ScheduledRepairOrder[] }>(
    `/admin/operations/calendar?from=${encodeURIComponent(from)}&to=${encodeURIComponent(to)}`,
    token,
    { signal },
  );

export const updateRepairPriority = (
  token: string,
  orderId: string,
  priority: "NORMAL" | "URGENT",
) =>
  apiRequest<{ order: { id: string; priority: "NORMAL" | "URGENT" } }>(
    `/admin/operations/orders/${orderId}/priority`,
    token,
    { method: "PATCH", body: JSON.stringify({ priority }) },
  );

export type RepairOrderIntakeFields = {
  deviceType: string;
  deviceBrand?: string;
  deviceModel?: string;
  deviceSerialNumber?: string;
  problem: string;
  contactPhone?: string;
  repairLocation: RepairLocation;
  useNewRepairScenario?: true;
  visitIsWithinCity?: boolean;
  visitCustomerDistanceKm?: number;
  city?: string;
  street?: string;
  house?: string;
  apartment?: string;
  entrance?: string;
  hasBarrier?: boolean;
  floor?: string;
  additionalPhone?: string;
  additionalInfo?: string;
  preferredAt?: string | null;
};

export type CreateCustomerRepairOrderInput = Omit<RepairOrderIntakeFields, "contactPhone"> & {
  contactPhone: string;
  customerDeviceId?: string;
  businessOrder?: boolean;
};

export type CreateAdminRepairOrderInput = RepairOrderIntakeFields & { customerId: string };

export const createOrder = (token: string, input: CreateCustomerRepairOrderInput) =>
  apiRequest<{ order: RepairOrder }>("/orders", token, {
    method: "POST",
    body: JSON.stringify(input),
  });

export const createAdminOrder = (token: string, input: CreateAdminRepairOrderInput) =>
  apiRequest<{ order: RepairOrder }>("/admin/orders", token, {
    method: "POST",
    body: JSON.stringify(input),
  });

export const updateRepairOrder = (
  token: string,
  orderId: string,
  input: Partial<
    Pick<
      RepairOrder,
      | "deviceType"
      | "deviceBrand"
      | "deviceModel"
      | "deviceSerialNumber"
      | "problem"
      | "contactPhone"
      | "city"
      | "street"
      | "house"
      | "apartment"
      | "entrance"
      | "hasBarrier"
      | "floor"
      | "additionalPhone"
      | "additionalInfo"
      | "preferredAt"
    >
  >,
) =>
  apiRequest<{ order: RepairOrder }>(`/orders/${orderId}`, token, {
    method: "PATCH",
    body: JSON.stringify(input),
  });

export const uploadRepairOrderPhoto = (token: string, orderId: string, file: File) =>
  apiRequest<{ photo: NonNullable<RepairOrder["photos"]>[number] }>(
    `/orders/${orderId}/photos`,
    token,
    {
      method: "POST",
      headers: { "Content-Type": file.type || "image/jpeg" },
      body: file,
    },
  );

export const createRepairOrderReview = (
  token: string,
  input: { orderId: string; rating: number; comment: string },
) =>
  apiRequest<{ review: { id: string } }>("/reviews", token, {
    method: "POST",
    body: JSON.stringify(input),
  });

export const uploadRepairOrderReviewPhoto = (token: string, reviewId: string, file: File) =>
  apiRequest<{ review: { id: string } }>(`/reviews/${reviewId}/image`, token, {
    method: "POST",
    headers: { "Content-Type": file.type || "image/jpeg" },
    body: file,
  });

export const addRepairOrderItem = (
  token: string,
  orderId: string,
  catalogItemId: string,
  quantity: number,
) =>
  apiRequest<{ order: RepairOrder }>(`/orders/${orderId}/items`, token, {
    method: "POST",
    body: JSON.stringify({ catalogItemId, quantity }),
  });

export const submitRepairEstimate = (
  token: string,
  orderId: string,
  input: {
    diagnosis: string;
    items: { catalogItemId: string; quantity: number }[];
  },
) =>
  apiRequest<{ estimate: RepairEstimate }>(`/orders/${orderId}/estimates`, token, {
    method: "POST",
    body: JSON.stringify(input),
  });

export const reviewRepairEstimate = (
  token: string,
  orderId: string,
  estimateId: string,
  decision: "APPROVED" | "DECLINED" | "NO_ANSWER" | "CALLBACK_LATER",
  note?: string,
  approvalMethod: "PHONE" | "CUSTOMER_PORTAL" = "PHONE",
) =>
  apiRequest<{ estimate: RepairEstimate }>(
    `/orders/${orderId}/estimates/${estimateId}/review`,
    token,
    {
      method: "PATCH",
      body: JSON.stringify({ decision, note, approvalMethod }),
    },
  );

export const saveRepairCompletionChecklist = (
  token: string,
  orderId: string,
  items: { orderItemId: string; completed: boolean }[],
) =>
  apiRequest<{ completionChecklist: RepairOrder["completionChecklist"] }>(
    `/orders/${orderId}/completion-checklist`,
    token,
    { method: "PUT", body: JSON.stringify({ items }) },
  );

export const saveRepairDeliveryChecklist = (
  token: string,
  orderId: string,
  checklist: RepairDeliveryChecklist,
) =>
  apiRequest<{ deliveryChecklist: RepairDeliveryChecklist }>(
    `/orders/${orderId}/delivery-checklist`,
    token,
    { method: "PUT", body: JSON.stringify({ checklist }) },
  );

export const setRepairPartsWait = (
  token: string,
  orderId: string,
  description: string,
  expectedAt: string | null,
) =>
  apiRequest<{ order: Pick<RepairOrder, "id" | "status"> }>(
    `/orders/${orderId}/parts-wait`,
    token,
    {
      method: "POST",
      body: JSON.stringify({ description, expectedAt }),
    },
  );

export const markRepairPartsReceived = (token: string, orderId: string) =>
  apiRequest<{ order: Pick<RepairOrder, "id" | "status"> }>(
    `/orders/${orderId}/parts-received`,
    token,
    { method: "POST", body: JSON.stringify({}) },
  );

export const requestRepairPickupAppointment = (
  token: string,
  orderId: string,
  requestedAt: string,
) =>
  apiRequest<{ order: Pick<RepairOrder, "id" | "status"> }>(
    `/orders/${orderId}/pickup-appointment`,
    token,
    { method: "POST", body: JSON.stringify({ requestedAt }) },
  );

export const saveRepairAppointment = (
  token: string,
  orderId: string,
  kind: "VISIT" | "PICKUP",
  appointmentAt: string,
) =>
  apiRequest<{
    order: Pick<RepairOrder, "id" | "status">;
    appointmentAt: string;
    changed: boolean;
  }>(`/orders/${orderId}/appointment`, token, {
    method: "PATCH",
    body: JSON.stringify({ kind, appointmentAt }),
  });

export const saveRepairWorkAct = (
  token: string,
  orderId: string,
  input: {
    expectedRevision: number;
    items: Pick<RepairWorkActLine, "lineId" | "orderItemId" | "catalogItemId" | "quantity">[];
  },
) =>
  apiRequest<{ workAct: RepairWorkAct }>(`/orders/${orderId}/work-act`, token, {
    method: "PUT",
    body: JSON.stringify(input),
  });

export const submitRepairWorkAct = (token: string, orderId: string, expectedRevision: number) =>
  apiRequest<{ workAct: RepairWorkAct }>(`/orders/${orderId}/work-act/submit`, token, {
    method: "PATCH",
    body: JSON.stringify({ expectedRevision }),
  });

export const reviewRepairWorkAct = (
  token: string,
  orderId: string,
  expectedRevision: number,
  includedLineIds: string[],
) =>
  apiRequest<{ workAct: RepairWorkAct }>(`/orders/${orderId}/work-act/review`, token, {
    method: "PATCH",
    body: JSON.stringify({ expectedRevision, includedLineIds, approvalMethod: "PHONE" }),
  });

export const updateRepairOrderItemQuantity = (
  token: string,
  orderId: string,
  itemId: string,
  quantity: number,
) =>
  apiRequest<{ order: RepairOrder }>(`/orders/${orderId}/items/${itemId}`, token, {
    method: "PATCH",
    body: JSON.stringify({ quantity }),
  });

export const removeRepairOrderItem = (token: string, orderId: string, itemId: string) =>
  apiRequest<{ order: RepairOrder }>(`/orders/${orderId}/items/${itemId}`, token, {
    method: "DELETE",
  });

export const getNews = (token: string, signal?: AbortSignal, previousFactId?: string) => {
  const query = previousFactId ? `?previousFactId=${encodeURIComponent(previousFactId)}` : "";

  return apiRequest<{
    articles: NewsArticle[];
    reviews: Review[];
    birthdayGreeting: PersonalBirthdayGreeting | null;
    technologyFact: TechnologyFact;
  }>(`/news${query}`, token, { signal });
};

export const getPublicTechnologyFact = (signal?: AbortSignal) =>
  apiRequest<{ technologyFact: TechnologyFact }>("/public/technology-fact", null, { signal });

export const getRepairCatalog = (token: string, signal?: AbortSignal) =>
  apiRequest<{ catalogItems: RepairCatalogItem[] }>("/catalog", token, { signal });

export const getShopProducts = (signal?: AbortSignal) =>
  apiRequest<{ products: ShopProduct[] }>("/shop/products", null, { signal });

export type ShopCraftItem = Pick<
  CraftItem,
  | "id"
  | "title"
  | "description"
  | "priceRub"
  | "imageObjectId"
  | "imageObjectIds"
  | "stockQuantity"
  | "customOrderAvailable"
>;

export const getShopCraftItems = (signal?: AbortSignal) =>
  apiRequest<{ items: ShopCraftItem[] }>("/shop/craft-items", null, { signal });

export const getShopCraftImageUrl = (craftItemId: string, objectId: string) =>
  `${apiBase}/shop/craft-items/${encodeURIComponent(craftItemId)}/images/${encodeURIComponent(objectId)}`;

export const getShopProductImageUrl = (productId: string, objectId: string) =>
  `${apiBase}/shop/products/${encodeURIComponent(productId)}/images/${encodeURIComponent(objectId)}`;

export const getMyShopOrders = (token: string, signal?: AbortSignal) =>
  apiRequest<{ orders: ShopOrder[] }>("/shop/orders", token, { signal });

export const getAdminShopOrders = (token: string, signal?: AbortSignal) =>
  apiRequest<{ orders: ShopOrder[] }>("/admin/shop/orders", token, { signal });

export const createShopOrder = (
  token: string,
  input: {
    items: (
      { catalogItemId: string; quantity: number } | { craftItemId: string; quantity: number }
    )[];
    customerNote: string;
    deliveryMethod: "PICKUP" | "COURIER";
    deliveryArea?: "MOSCOW" | "MOSCOW_REGION";
    deliveryCity?: string;
    deliveryAddress?: string;
    deliveryRequestNote?: string;
  },
) =>
  apiRequest<{ order: ShopOrder }>("/shop/orders", token, {
    method: "POST",
    body: JSON.stringify(input),
  });

export const offerShopDelivery = (
  token: string,
  orderId: string,
  deliveryFeeRub: number,
  deliveryWindow: string,
) =>
  apiRequest<{ order: ShopOrder }>(`/admin/shop/orders/${orderId}/delivery-offer`, token, {
    method: "PATCH",
    body: JSON.stringify({ deliveryFeeRub, deliveryWindow }),
  });

export const respondToShopDeliveryOffer = (token: string, orderId: string, accept: boolean) =>
  apiRequest<{ order: ShopOrder }>(`/shop/orders/${orderId}/delivery-response`, token, {
    method: "PATCH",
    body: JSON.stringify({ accept }),
  });

export const cancelPickupShopOrder = (token: string, orderId: string) =>
  apiRequest<{ order: ShopOrder }>(`/shop/orders/${orderId}/cancel`, token, {
    method: "PATCH",
  });

export const updateShopOrderStatus = (
  token: string,
  orderId: string,
  status: Extract<ShopOrderStatus, "CONFIRMED" | "COMPLETED" | "CANCELLED">,
) =>
  apiRequest<{ order: ShopOrder }>(`/admin/shop/orders/${orderId}/status`, token, {
    method: "PATCH",
    body: JSON.stringify({ status }),
  });

export const getCustomerServicePrices = (
  token: string,
  signal?: AbortSignal,
  deviceType?: RepairDeviceType,
) =>
  apiRequest<{ prices: CustomerServicePrice[] }>(
    `/customer/service-prices${deviceType ? `?deviceType=${deviceType}` : ""}`,
    token,
    {
      signal,
    },
  );

export const getPublicServices = (signal?: AbortSignal, deviceType?: RepairDeviceType) =>
  apiRequest<{ services: PublicService[] }>(
    `/public/services${deviceType ? `?deviceType=${deviceType}` : ""}`,
    null,
    {
      signal,
    },
  );

export const getAdminCustomers = (
  token: string,
  search = "",
  page = 1,
  pageSize = 20,
  signal?: AbortSignal,
) =>
  apiRequest<AdminCustomerPage>(
    `/admin/customers?search=${encodeURIComponent(search)}&page=${page}&pageSize=${pageSize}`,
    token,
    { signal },
  );

export const uploadIntakeMedia = (token: string, orderId: string, file: File) =>
  apiRequest<{ intake: RepairOrderIntake }>(`/orders/${orderId}/intake/media`, token, {
    method: "POST",
    headers: { "Content-Type": file.type || "image/jpeg" },
    body: file,
  });

export const saveOrderIntake = (
  token: string,
  orderId: string,
  input: Partial<
    Pick<
      RepairOrderIntake,
      "conditionSummary" | "serialNumber" | "includedAccessories" | "intakeNotes"
    >
  > & { checklist?: RepairIntakeChecklist },
) =>
  apiRequest<{ intake: RepairOrderIntake }>(`/orders/${orderId}/intake`, token, {
    method: "PUT",
    body: JSON.stringify(input),
  });

export type RepairOrderReleaseSummary = {
  orderId: string;
  serviceNumber: string;
  totalRub: number;
  repairSubtotalRub: number;
  diagnosisFeeRub: number;
  visitFeeRub: number;
  bonusDiscountRub: number;
  maxBonusDiscountRub?: number;
  redeemBonuses?: boolean;
  amountDueRub: number;
  paymentStatus: "PENDING" | "PAID";
  paymentMethod: RepairReceipt["paymentMethod"];
  paymentMethods: NonNullable<RepairReceipt["paymentMethod"]>[];
};

export const getRepairOrderReleaseSummary = (token: string, orderId: string) =>
  apiRequest<RepairOrderReleaseSummary>(`/orders/${orderId}/release-summary`, token);

export const releaseRepairOrder = (
  token: string,
  orderId: string,
  input: {
    expectedAmountRub: number;
    paymentMethod?: NonNullable<RepairReceipt["paymentMethod"]>;
    redeemBonuses?: boolean;
  },
) =>
  apiRequest<{ order: RepairOrder; receipt: RepairReceipt; warranty: RepairWarranty }>(
    `/orders/${orderId}/release`,
    token,
    { method: "POST", body: JSON.stringify(input) },
  );

export const verifyRepairVisitDistance = (
  token: string,
  orderId: string,
  input: { isWithinCity: boolean; distanceKm: number },
) =>
  apiRequest<{ order: RepairOrder }>(`/orders/${orderId}/visit-distance`, token, {
    method: "PATCH",
    body: JSON.stringify(input),
  });

export const consentRepairVisitPickup = (token: string, orderId: string) =>
  apiRequest<{ order: RepairOrder }>(`/orders/${orderId}/visit-pickup`, token, {
    method: "POST",
    body: JSON.stringify({ customerConsent: true, approvalMethod: "PHONE" }),
  });

export const completeOnsiteRepair = (
  token: string,
  orderId: string,
  input: {
    repairAgreed: boolean;
    repairPriceRub: number;
    paymentMethod: "CASH" | "BANK_TRANSFER";
  },
) =>
  apiRequest<{
    order: RepairOrder;
    receipt: RepairReceipt;
    warranty: RepairWarranty | null;
  }>(`/orders/${orderId}/onsite-completion`, token, {
    method: "POST",
    body: JSON.stringify({ ...input, approvalMethod: "PHONE" }),
  });

export const createAdminCustomer = (
  token: string,
  input: { email: string | null; displayName: string; phoneNumber?: string },
) =>
  apiRequest<NewAdminCustomer>("/admin/customers", token, {
    method: "POST",
    body: JSON.stringify(input),
  });

export const updateAdminCustomer = (
  token: string,
  customerId: string,
  input: { email?: string; displayName: string; phoneNumber?: string | null },
) =>
  apiRequest<{ customer: AdminCustomer }>(`/admin/customers/${customerId}`, token, {
    method: "PATCH",
    body: JSON.stringify(input),
  });

export const deleteAdminCustomer = (token: string, customerId: string) =>
  apiRequest<{
    customer: Pick<AdminCustomer, "id" | "email" | "displayName">;
  }>(`/admin/customers/${customerId}`, token, { method: "DELETE" });

export const createRepairCatalogItem = (
  token: string,
  input: Pick<RepairCatalogItem, "type" | "name" | "unitPriceRub"> & {
    deviceTypes?: RepairDeviceType[];
    serviceCategory?: RepairCatalogServiceCategory | null;
    description?: string | null;
    stockQuantity?: number;
    minimumStockQuantity?: number;
  },
) =>
  apiRequest<{ catalogItem: RepairCatalogItem }>("/catalog", token, {
    method: "POST",
    body: JSON.stringify(input),
  });

export const updateRepairCatalogItem = (
  token: string,
  id: string,
  input: Partial<
    Pick<
      RepairCatalogItem,
      | "type"
      | "deviceTypes"
      | "serviceCategory"
      | "name"
      | "description"
      | "unitPriceRub"
      | "stockQuantity"
      | "minimumStockQuantity"
      | "active"
    >
  >,
) =>
  apiRequest<{ catalogItem: RepairCatalogItem }>(`/catalog/${id}`, token, {
    method: "PATCH",
    body: JSON.stringify(input),
  });

export const deleteRepairCatalogItem = (token: string, id: string) =>
  apiRequest<void>(`/catalog/${id}`, token, { method: "DELETE" });

export const updateCatalogInventory = (
  token: string,
  id: string,
  input: Pick<RepairCatalogItem, "stockQuantity" | "minimumStockQuantity">,
) =>
  apiRequest<{ catalogItem: RepairCatalogItem }>(`/catalog/${id}/inventory`, token, {
    method: "PATCH",
    body: JSON.stringify(input),
  });

export const uploadCatalogProductImage = (token: string, catalogItemId: string, file: File) =>
  uploadAdminImage(`/catalog/${catalogItemId}/images`, token, file);

export const deleteCatalogProductImage = (token: string, catalogItemId: string, objectId: string) =>
  apiRequest<{ catalogItem: RepairCatalogItem }>(
    `/catalog/${catalogItemId}/images/${encodeURIComponent(objectId)}`,
    token,
    { method: "DELETE" },
  );

export const createNews = (
  token: string,
  input: Partial<NewsArticle> & Pick<NewsArticle, "title" | "content">,
) =>
  apiRequest<{ article: NewsArticle }>("/news", token, {
    method: "POST",
    body: JSON.stringify(input),
  });

export const updateNews = (token: string, id: string, input: Partial<NewsArticle>) =>
  apiRequest<{ article: NewsArticle }>(`/news/${id}`, token, {
    method: "PATCH",
    body: JSON.stringify(input),
  });

export const deleteNews = (token: string, id: string) =>
  apiRequest<void>(`/news/${id}`, token, { method: "DELETE" });

export const getReviews = (token: string, signal?: AbortSignal) =>
  apiRequest<{ reviews: Review[] }>("/reviews", token, { signal });

export const getPublicReviews = (signal?: AbortSignal) =>
  apiRequest<{ reviews: PublicReview[] }>("/public/reviews", null, { signal });

export const getPublicWorkStories = (signal?: AbortSignal) =>
  apiRequest<{ stories: PublicWorkStory[] }>("/public/work-stories", null, { signal });

export const getPublicWorkStoryImageUrl = (storyId: string) =>
  `${apiBase || "/api"}/public/work-stories/${storyId}/image`;

export const getPublicReviewImageUrl = (reviewId: string, kind: ReviewShowcaseImageKind) =>
  `${apiBase || "/api"}/public/reviews/${reviewId}/image/${kind}`;

export const uploadReviewShowcaseImage = (
  token: string,
  reviewId: string,
  kind: ReviewShowcaseImageKind,
  file: File,
  clientPhotoConsent: boolean,
) =>
  apiRequest<{ review: Review }>(
    `/admin/reviews/${reviewId}/showcase-image/${kind}${
      kind === "client" ? `?clientPhotoConsent=${clientPhotoConsent}` : ""
    }`,
    token,
    {
      method: "POST",
      headers: { "Content-Type": file.type || "image/jpeg" },
      body: file,
    },
  );

export const deleteReviewShowcaseImage = (
  token: string,
  reviewId: string,
  kind: ReviewShowcaseImageKind,
) =>
  apiRequest<{ review: Review }>(`/admin/reviews/${reviewId}/showcase-image/${kind}`, token, {
    method: "DELETE",
  });

export const getCompany = (signal?: AbortSignal) =>
  apiRequest<{ company: CompanyInfo }>("/about", null, { signal });

export const updateCompany = (token: string, company: CompanyInfo) =>
  apiRequest<{ company: CompanyInfo }>("/about", token, {
    method: "PUT",
    body: JSON.stringify(company),
  });

export const updateCompanyRequisites = (token: string, requisites: string) =>
  apiRequest<{ requisites: string }>("/admin/company/requisites", token, {
    method: "PUT",
    body: JSON.stringify({ requisites }),
  });

export const getRepairOrderIntake = (signal?: AbortSignal) =>
  apiRequest<RepairOrderIntakeSettings>("/company/order-intake", null, {
    signal,
  });

export const updateRepairOrderIntake = (token: string, acceptingNewOrders: boolean) =>
  apiRequest<RepairOrderIntakeSettings>("/admin/company/order-intake", token, {
    method: "PUT",
    body: JSON.stringify({ acceptingNewOrders }),
  });

export const getClosureAnnouncement = (signal?: AbortSignal) =>
  apiRequest<ClosureAnnouncementSettings>("/company/closure-announcement", null, {
    signal,
  });

export const updateClosureAnnouncement = (token: string, settings: ClosureAnnouncementSettings) =>
  apiRequest<ClosureAnnouncementSettings>("/admin/company/closure-announcement", token, {
    method: "PUT",
    body: JSON.stringify(settings),
  });

export const getFlowingFireSettings = (signal?: AbortSignal) =>
  apiRequest<FlowingFireSettings>("/company/flowing-fire-settings", null, { signal });

export const updateFlowingFireSettings = (token: string, settings: FlowingFireSettings) =>
  apiRequest<FlowingFireSettings>("/admin/company/flowing-fire-settings", token, {
    method: "PUT",
    body: JSON.stringify(settings),
  });

export const getCatalogVisibility = (signal?: AbortSignal) =>
  apiRequest<CatalogVisibilitySettings>("/company/catalog-visibility", null, {
    signal,
  });

export const updateCatalogVisibility = (token: string, settings: CatalogVisibilitySettings) =>
  apiRequest<CatalogVisibilitySettings>("/admin/company/catalog-visibility", token, {
    method: "PUT",
    body: JSON.stringify(settings),
  });

export const updateProfile = (
  token: string,
  phoneNumber: string,
  gender?: "MALE" | "FEMALE" | null,
  birthDate?: string | null,
) =>
  apiRequest<{ user: User }>("/auth/profile", token, {
    method: "PATCH",
    body: JSON.stringify({
      phoneNumber: phoneNumber.trim() || null,
      ...(gender !== undefined ? { gender } : {}),
      ...(birthDate !== undefined ? { birthDate: birthDate || null } : {}),
    }),
  });

export const requestMaxEmailLoginCode = (token: string, email: string) =>
  apiRequest<{ message: string; expiresInSeconds: number }>(
    "/auth/profile/email-login/request",
    token,
    {
      method: "POST",
      body: JSON.stringify({ email }),
    },
  );

export const confirmMaxEmailLogin = (
  token: string,
  email: string,
  code: string,
  newPassword: string,
) =>
  apiRequest<{ user: User }>("/auth/profile/email-login/confirm", token, {
    method: "POST",
    body: JSON.stringify({ email, code, newPassword }),
  });

export const getTelegramStatus = (token: string, signal?: AbortSignal) =>
  apiRequest<{ connected: boolean }>("/auth/telegram/status", token, { signal });

export const requestTelegramLink = (token: string) =>
  apiRequest<{ url: string; expiresAt: string }>("/auth/telegram/link", token, {
    method: "POST",
  });

export const disconnectTelegram = (token: string) =>
  apiRequest<void>("/auth/telegram/link", token, { method: "DELETE" });

export const getMaxStatus = (token: string, signal?: AbortSignal) =>
  apiRequest<{ available: boolean; connected: boolean }>("/auth/max/status", token, {
    signal,
  });

export const requestMaxLink = (token: string) =>
  apiRequest<{ url: string; expiresAt: string }>("/auth/max/link", token, {
    method: "POST",
  });

export const disconnectMax = (token: string) =>
  apiRequest<void>("/auth/max/link", token, { method: "DELETE" });

export const changePassword = (token: string, currentPassword: string, newPassword: string) =>
  apiRequest<AuthResponse>("/auth/change-password", token, {
    method: "POST",
    body: JSON.stringify({ currentPassword, newPassword }),
  });

export const deleteOwnAccount = (token: string) =>
  apiRequest<{ deleted: boolean }>("/customer/account", token, {
    method: "DELETE",
  });

export const setExpectedCompletion = (
  token: string,
  orderId: string,
  expectedCompletionAt: string | null,
  note?: string,
) =>
  apiRequest<{ order: RepairOrder }>(`/orders/${orderId}/expected-completion`, token, {
    method: "PATCH",
    body: JSON.stringify({ expectedCompletionAt, note }),
  });

export const searchOrders = (
  token: string,
  serviceNumber: string,
  signal?: AbortSignal,
  scope?: OrderScope,
) => {
  const query = new URLSearchParams({ serviceNumber });
  if (scope) query.set("scope", scope);
  return apiRequest<{ orders: RepairOrder[] }>(`/orders/search?${query.toString()}`, token, {
    signal,
  });
};

export const getStaff = (token: string, signal?: AbortSignal) =>
  apiRequest<{
    staff: StaffMember[];
    permissionOptions: StaffPermissionOption[];
  }>("/staff", token, { signal });

export const getTechnicianProfile = (token: string, userId: string, signal?: AbortSignal) =>
  apiRequest<{ profile: TechnicianProfile }>(`/staff/${userId}/profile`, token, { signal });

export const saveTechnicianProfile = (
  token: string,
  userId: string,
  input: {
    displayName: string;
    phoneNumber: string | null;
    experienceYears: number | null;
    homeAddress: string;
  },
) =>
  apiRequest<{ profile: TechnicianProfile }>(`/staff/${userId}/profile`, token, {
    method: "PUT",
    body: JSON.stringify(input),
  });

export const uploadAvatar = async (token: string, file: File) => {
  const form = new FormData();
  form.append("file", file);
  return apiRequest<{ user: User }>("/media/avatar", token, { method: "POST", body: form });
};

export const setRepairPhotoPortfolioConsent = (
  token: string,
  orderId: string,
  photoId: string,
  consent: boolean,
) =>
  apiRequest<{ consent: boolean }>(
    `/orders/${orderId}/photos/${photoId}/portfolio-consent`,
    token,
    { method: "PATCH", body: JSON.stringify({ consent }) },
  );

export const createStaff = (
  token: string,
  input: {
    email: string;
    displayName: string;
    phoneNumber?: string;
    permissions: StaffPermission[];
    fullAdministrator?: boolean;
  },
) =>
  apiRequest<{
    staff: Pick<
      StaffMember,
      "id" | "displayName" | "email" | "login" | "role" | "isAdminAssistant" | "permissions"
    >;
    temporaryPassword: string;
  }>("/staff", token, {
    method: "POST",
    body: JSON.stringify(input),
  });

export const updateTechnician = (
  token: string,
  userId: string,
  input: {
    salaryRatePercent?: number;
    permissions?: StaffPermission[];
    displayName?: string;
    phoneNumber?: string | null;
  },
) =>
  apiRequest<{ staff: StaffMember }>(`/staff/${userId}`, token, {
    method: "PATCH",
    body: JSON.stringify(input),
  });

export const setStaffActive = (token: string, userId: string, active: boolean) =>
  apiRequest<{ staff: StaffMember }>(`/staff/${userId}/active`, token, {
    method: "PATCH",
    body: JSON.stringify({ active }),
  });

export const terminateStaff = (token: string, userId: string) =>
  apiRequest<{ staff: StaffMember }>(`/staff/${userId}/terminate`, token, {
    method: "POST",
  });

export const assignOrder = (token: string, orderId: string, technicianId: string) =>
  apiRequest<{ order: RepairOrder }>(`/orders/${orderId}/assign`, token, {
    method: "PATCH",
    body: JSON.stringify({ technicianId }),
  });

export const updateOrderStatus = (token: string, orderId: string, status: string) =>
  apiRequest<{ order: RepairOrder }>(`/orders/${orderId}/status`, token, {
    method: "PATCH",
    body: JSON.stringify({ status }),
  });

export const requestRepairOrderReview = (token: string, orderId: string) =>
  apiRequest<RepairReviewRequestResult>(`/orders/${orderId}/review-request`, token, {
    method: "POST",
  });

export const completeRepairDiagnosis = (token: string, orderId: string) =>
  apiRequest<{ order: RepairOrder }>(`/orders/${orderId}/diagnosis-completed`, token, {
    method: "POST",
  });

export const markTechnicianRepairCompleted = (token: string, orderId: string) =>
  apiRequest<{ order: RepairOrder }>(`/orders/${orderId}/technician-completed`, token, {
    method: "POST",
    body: JSON.stringify({}),
  });

export const requestBonusRedemption = (token: string, orderId: string, redeemBonuses: boolean) =>
  apiRequest<{ order: RepairOrder }>(`/orders/${orderId}/bonus-redemption`, token, {
    method: "PATCH",
    body: JSON.stringify({ redeemBonuses }),
  });

export const createRepairReceipt = (
  token: string,
  orderId: string,
  draft: ReceiptDraft = { itemQuantities: [], freeSaleItems: [] },
) =>
  apiRequest<{ receipt: RepairReceipt }>(`/orders/${orderId}/receipt`, token, {
    method: "POST",
    body: JSON.stringify(draft),
  });

export const markReceiptPaid = (
  token: string,
  orderId: string,
  paymentMethod: NonNullable<RepairReceipt["paymentMethod"]>,
) =>
  apiRequest<{ receipt: RepairReceipt }>(`/orders/${orderId}/receipt/payment`, token, {
    method: "PATCH",
    body: JSON.stringify({ paymentMethod }),
  });

export const getCraftItems = (token: string, signal?: AbortSignal) =>
  apiRequest<{ items: CraftItem[] }>("/craft-items", token, { signal });

export const createCraftOrder = (
  token: string,
  input: { itemId?: string | null; quantity: number; note: string; customTitle?: string },
) =>
  apiRequest<{ order: CraftOrder }>("/craft-orders", token, {
    method: "POST",
    body: JSON.stringify(input),
  });

export const getCraftOrders = (token: string, signal?: AbortSignal) =>
  apiRequest<{ orders: CraftOrder[] }>("/craft-orders", token, { signal });

export const updateCraftOrder = (
  token: string,
  id: string,
  data: {
    status?: CraftOrder["status"];
    quotedPriceRub?: number | null;
    assignedTechnicianId?: string | null;
  },
) =>
  apiRequest<{ order: CraftOrder }>(`/craft-orders/${id}`, token, {
    method: "PATCH",
    body: JSON.stringify(data),
  });

export const markCraftReceiptPaid = (
  token: string,
  id: string,
  paymentMethod: NonNullable<CraftOrderReceipt["paymentMethod"]>,
) =>
  apiRequest<{ receipt: CraftOrderReceipt }>(`/craft-orders/${id}/receipt/payment`, token, {
    method: "PATCH",
    body: JSON.stringify({ paymentMethod }),
  });

export const getCraftOrderChat = (token: string, id: string, signal?: AbortSignal) =>
  apiRequest<{ chat: CraftOrderChat }>(`/craft-orders/${id}/chat`, token, { signal });

export const getRepairOrderChat = (token: string, id: string, signal?: AbortSignal) =>
  apiRequest<{ chat: RepairOrderChat }>(`/orders/${id}/chat`, token, { signal });

export const getAdminRepairChatNotifications = (token: string, signal?: AbortSignal) =>
  apiRequest<AdminRepairChatNotifications>("/admin/chat-notifications", token, { signal });

export const markRepairOrderChatRead = (token: string, id: string, messageId: string) =>
  apiRequest<void>(`/orders/${id}/chat/read`, token, {
    method: "POST",
    body: JSON.stringify({ messageId }),
  });

export const joinAdminToRepairOrderChat = (token: string, id: string) =>
  apiRequest<{ chat: RepairOrderChat }>(`/orders/${id}/chat/join-admin`, token, {
    method: "POST",
  });

export const requestRepairOrderChatAdministrator = (token: string, id: string) =>
  apiRequest<{ chat: RepairOrderChat }>(`/orders/${id}/chat/request-admin`, token, {
    method: "POST",
  });

export const sendRepairOrderChatMessage = (token: string, id: string, content: string) =>
  apiRequest<{ chat: RepairOrderChat }>(`/orders/${id}/chat/messages`, token, {
    method: "POST",
    body: JSON.stringify({ content }),
  });

export const sendCraftOrderChatMessage = (token: string, id: string, content: string) =>
  apiRequest<{ chat: CraftOrderChat }>(`/craft-orders/${id}/chat/messages`, token, {
    method: "POST",
    body: JSON.stringify({ content }),
  });

export const getSupportChat = (token: string, signal?: AbortSignal) =>
  apiRequest<{ chat: SupportChat }>("/support/chat", token, { signal });

export const sendSupportChatMessage = (token: string, content: string) =>
  apiRequest<{ chat: SupportChat }>("/support/chat/messages", token, {
    method: "POST",
    body: JSON.stringify({ content }),
  });

export const getAdminSupportChats = (token: string, signal?: AbortSignal) =>
  apiRequest<{ chats: SupportChatInboxItem[] }>("/admin/support/chats", token, { signal });

export const getAdminSupportChat = (token: string, customerId: string, signal?: AbortSignal) =>
  apiRequest<{ chat: SupportChat }>(`/admin/support/chats/${customerId}`, token, { signal });

export const sendAdminSupportMessage = (token: string, customerId: string, content: string) =>
  apiRequest<{ chat: SupportChat }>(`/admin/support/chats/${customerId}/messages`, token, {
    method: "POST",
    body: JSON.stringify({ content }),
  });

export const submitCustomerFeedback = (
  token: string,
  type: CustomerFeedbackType,
  content: string,
) =>
  apiRequest<{ feedback: CustomerFeedbackSubmission }>("/customer/feedback", token, {
    method: "POST",
    body: JSON.stringify({ type, content }),
  });

export const getAdminCustomerFeedback = (token: string, signal?: AbortSignal) =>
  apiRequest<{ feedback: CustomerFeedback[] }>("/admin/feedback", token, { signal });

export const updateAdminCustomerFeedbackStatus = (
  token: string,
  feedbackId: string,
  status: CustomerFeedbackStatus,
) =>
  apiRequest<{ feedback: CustomerFeedback }>(`/admin/feedback/${feedbackId}/status`, token, {
    method: "PATCH",
    body: JSON.stringify({ status }),
  });

export const uploadCraftOrderChatImage = async (token: string, id: string, file: File) => {
  const response = await localizedFetch(`${apiBase}/craft-orders/${id}/chat/image`, {
    method: "POST",
    headers: { Authorization: `Bearer ${token}`, "Content-Type": file.type },
    body: file,
  });
  if (!response.ok) throw new Error(`Не удалось отправить фото (${response.status}).`);
  return readLocalizedJson<{ message: CraftOrderChatMessage }>(
    response,
    "Не удалось прочитать ответ сервера после загрузки фото.",
  );
};

export const createCraftItem = (
  token: string,
  item: Omit<CraftItem, "id" | "imageObjectId" | "imageObjectIds">,
) =>
  apiRequest<{ item: CraftItem }>("/craft-items", token, {
    method: "POST",
    body: JSON.stringify(item),
  });

export const updateCraftItem = (token: string, id: string, item: Partial<CraftItem>) =>
  apiRequest<{ item: CraftItem }>(`/craft-items/${id}`, token, {
    method: "PATCH",
    body: JSON.stringify(item),
  });

export const deleteCraftItem = (token: string, id: string) =>
  apiRequest<void>(`/craft-items/${id}`, token, { method: "DELETE" });

export const uploadCraftItemImage = async (token: string, id: string, file: File) => {
  const response = await localizedFetch(`${apiBase}/craft-items/${id}/images`, {
    method: "POST",
    headers: { Authorization: `Bearer ${token}`, "Content-Type": file.type },
    body: file,
  });
  if (!response.ok) {
    const body = (await response.json().catch(() => null)) as {
      error?: { message?: string };
      message?: string;
    } | null;
    throw new Error(russianErrorMessage(body?.error?.message ?? body?.message, response.status));
  }
  return readLocalizedJson<{ item: CraftItem }>(
    response,
    "Не удалось прочитать ответ сервера после загрузки фотографии.",
  );
};

export const deleteCraftItemImage = (token: string, id: string, objectId: string) =>
  apiRequest<{ item: CraftItem }>(
    `/craft-items/${id}/images/${encodeURIComponent(objectId)}`,
    token,
    { method: "DELETE" },
  );

export const getLoyalty = (token: string, signal?: AbortSignal) =>
  apiRequest<{ balance: number; transactions: LoyaltyTransaction[] }>("/loyalty/me", token, {
    signal,
  });

export const getReferralProgram = (token: string, signal?: AbortSignal) =>
  apiRequest<ReferralProgram>("/referrals/me", token, { signal });

export const getSalarySummary = (token: string, timeZone: string, signal?: AbortSignal) =>
  apiRequest<SalarySummary>(`/salary?timeZone=${encodeURIComponent(timeZone)}`, token, { signal });

export const getMonthlySalaryReports = (token: string, signal?: AbortSignal) =>
  apiRequest<{ reports: MonthlySalaryReport[] }>("/admin/salary-reports", token, { signal });

export const getMonthlySalaryReportAdjustments = (
  token: string,
  reportId: string,
  signal?: AbortSignal,
) =>
  apiRequest<MonthlySalaryReportAdjustments>(
    `/admin/salary-reports/${encodeURIComponent(reportId)}/adjustments`,
    token,
    { signal },
  );

export const createMonthlySalaryReportAdjustment = (
  token: string,
  reportId: string,
  input: {
    technicianId: string;
    type: TechnicianPayrollAdjustmentType;
    amountRub: number;
    description: string;
    occurredAt: string;
  },
) =>
  apiRequest<{
    adjustment: MonthlySalaryReportAdjustment;
    workbookCurrent: boolean;
    type: TechnicianPayrollAdjustmentType;
  }>(`/admin/salary-reports/${encodeURIComponent(reportId)}/adjustments`, token, {
    method: "POST",
    body: JSON.stringify(input),
  });

export const voidMonthlySalaryReportAdjustment = (
  token: string,
  reportId: string,
  adjustmentId: string,
  reason: string,
) =>
  apiRequest<{ voided: true; workbookCurrent: boolean }>(
    `/admin/salary-reports/${encodeURIComponent(reportId)}/adjustments/${encodeURIComponent(adjustmentId)}/void`,
    token,
    { method: "POST", body: JSON.stringify({ reason }) },
  );

export const downloadMonthlySalaryReport = async (
  token: string,
  reportId: string,
  signal?: AbortSignal,
): Promise<Blob> => {
  const response = await localizedFetch(
    `${apiBase}/admin/salary-reports/${encodeURIComponent(reportId)}/file`,
    {
      headers: { Authorization: `Bearer ${token}` },
      signal,
    },
  );
  if (!response.ok) {
    const payload = (await response.json().catch(() => null)) as {
      error?: { code?: unknown; message?: unknown };
    } | null;
    throw new ApiRequestError(
      typeof payload?.error?.code === "string" ? payload.error.code : "REQUEST_FAILED",
      response.status,
      russianErrorMessage(payload?.error?.message, response.status),
    );
  }
  const contentType = response.headers.get("content-type")?.split(";", 1)[0];
  if (contentType !== "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet") {
    throw new ApiRequestError(
      "INVALID_RESPONSE",
      response.status,
      "Сервер вернул файл неподдерживаемого формата.",
    );
  }
  return response.blob();
};

export const getAdminLoyalty = (token: string, signal?: AbortSignal) =>
  apiRequest<{ customers: LoyaltyCustomer[] }>("/admin/loyalty", token, { signal });

export const getBanners = (token: string, signal?: AbortSignal) =>
  apiRequest<{ banners: SiteBanner[] }>("/banners", token, { signal });

export const getCustomerOffers = (token: string, signal?: AbortSignal) =>
  apiRequest<{ offers: CustomerOffer[] }>("/offers", token, { signal });

export const getPublicCustomerOffers = (signal?: AbortSignal) =>
  apiRequest<{
    offers: PublicCustomerOffer[];
    completedOffers?: PublicCompletedCustomerOffer[];
  }>("/public/offers", null, { signal });

export const getPublicCustomerOfferPrizeImageUrl = (offerId: string, place: number) =>
  `${apiBase}/public/offers/${encodeURIComponent(offerId)}/prizes/${place}/image`;

export const participateInCustomerOffer = (token: string, offerId: string) =>
  apiRequest<{
    participation: {
      id: string;
      joinedAt: string;
      place: number | null;
    };
    alreadyParticipating: boolean;
  }>(`/offers/${offerId}/participate`, token, {
    method: "POST",
    body: JSON.stringify({}),
  });

export const getAdminCustomerOffers = (token: string, signal?: AbortSignal) =>
  apiRequest<{ offers: AdminCustomerOffer[] }>("/admin/offers", token, { signal });

export const createAdminCustomerOffer = (token: string, offer: CreateCustomerOfferInput) =>
  apiRequest<{ offer: AdminCustomerOffer }>("/admin/offers", token, {
    method: "POST",
    body: JSON.stringify(offer),
  });

export const uploadAdminCustomerOfferPrizeImage = (
  token: string,
  offerId: string,
  place: number,
  file: File,
) =>
  uploadAdminImage(
    `/admin/offers/${encodeURIComponent(offerId)}/prizes/${place}/image`,
    token,
    file,
  );

export const deleteAdminCustomerOfferPrizeImage = (token: string, offerId: string, place: number) =>
  apiRequest<void>(`/admin/offers/${encodeURIComponent(offerId)}/prizes/${place}/image`, token, {
    method: "DELETE",
  });

export const updateAdminCustomerOffer = (token: string, offerId: string, isPublished: boolean) =>
  apiRequest<{ offer: AdminCustomerOffer }>(`/admin/offers/${offerId}`, token, {
    method: "PATCH",
    body: JSON.stringify({ isPublished }),
  });

export const deleteAdminCustomerOffer = (token: string, offerId: string) =>
  apiRequest<void>(`/admin/offers/${offerId}`, token, { method: "DELETE" });

export const drawAdminCustomerOffer = (token: string, offerId: string) =>
  apiRequest<{ offer: AdminCustomerOffer }>(`/admin/offers/${offerId}/draw`, token, {
    method: "POST",
  });

export const publishAdminCustomerOfferResults = (token: string, offerId: string) =>
  apiRequest<{ offer: AdminCustomerOffer }>(`/admin/offers/${offerId}/publish-results`, token, {
    method: "POST",
  });

export const createBanner = (
  token: string,
  banner: Omit<SiteBanner, "id" | "imageObjectId" | "videoObjectId">,
) =>
  apiRequest<{ banner: SiteBanner }>("/banners", token, {
    method: "POST",
    body: JSON.stringify(banner),
  });

export const updateBanner = (token: string, id: string, banner: Partial<SiteBanner>) =>
  apiRequest<{ banner: SiteBanner }>(`/banners/${id}`, token, {
    method: "PATCH",
    body: JSON.stringify(banner),
  });

export const deleteBanner = (token: string, id: string) =>
  apiRequest<void>(`/banners/${id}`, token, { method: "DELETE" });

export const uploadAdminMedia = async (path: string, token: string, file: File) => {
  const response = await localizedFetch(`${apiBase}${path}`, {
    method: "POST",
    headers: { Authorization: `Bearer ${token}`, "Content-Type": file.type },
    body: file,
  });
  if (!response.ok) throw new Error(`Не удалось загрузить медиафайл (${response.status}).`);
  return readLocalizedJson<unknown>(response, "Не удалось прочитать результат загрузки файла.");
};

export const uploadAdminImage = uploadAdminMedia;

export const fetchProtectedMedia = async (
  token: string,
  objectId: string,
  signal?: AbortSignal,
) => {
  const response = await localizedFetch(`${apiBase}/media/${encodeURIComponent(objectId)}`, {
    signal,
    headers: { Authorization: `Bearer ${token}` },
  });
  if (!response.ok) throw new Error(`Не удалось загрузить изображение (${response.status}).`);
  return response.blob();
};

export const getAndroidApk = (signal?: AbortSignal) =>
  apiRequest<{ apk: AndroidApkInfo }>("/android-app", null, { signal });

export const getSeasonalTheme = (signal?: AbortSignal) =>
  apiRequest<SeasonalThemeState>("/seasonal-theme", null, { signal });

export const setSeasonalTheme = (token: string, season: SeasonalSeasonChoice) =>
  apiRequest<SeasonalThemeState>("/seasonal-theme", token, {
    method: "PUT",
    body: JSON.stringify({ season }),
  });

export const getAdminAndroidApk = (token: string, signal?: AbortSignal) =>
  apiRequest<{ apk: AndroidApkInfo }>("/admin/android-app", token, { signal });

export const uploadAndroidApk = (token: string, file: File) =>
  apiRequest<{ apk: AndroidApkInfo; cleanupPending: boolean }>("/admin/android-app", token, {
    method: "POST",
    headers: {
      "Content-Type": "application/vnd.android.package-archive",
    },
    body: file,
  });

export const deleteAndroidApk = (token: string) =>
  apiRequest<{ apk: AndroidApkInfo; cleanupPending: boolean }>("/admin/android-app", token, {
    method: "DELETE",
  });

export const cleanupAndroidApk = (token: string) =>
  apiRequest<{ cleanupPending: boolean; pendingDeletionCount: number }>(
    "/admin/android-app/cleanup",
    token,
    { method: "POST" },
  );

export const notifyAndroidApkUpdate = (token: string) =>
  apiRequest<{
    recipientCount: number;
    deviceCount: number;
    deliverySucceeded: boolean;
  }>("/admin/android-app/notify", token, { method: "POST" });

export const getAndroidApkDownloadUrl = () => `${apiBase || "/api"}/android-app/download`;

export const getAdminWebUchetApk = (token: string, signal?: AbortSignal) =>
  apiRequest<{ apk: WebUchetApkInfo }>("/admin/web-uchet-app", token, { signal });

export const uploadAdminWebUchetApk = (token: string, file: File) =>
  apiRequest<{ apk: WebUchetApkInfo; cleanupPending: boolean }>("/admin/web-uchet-app", token, {
    method: "POST",
    headers: { "Content-Type": "application/vnd.android.package-archive" },
    body: file,
  });

export const deleteAdminWebUchetApk = (token: string) =>
  apiRequest<{ apk: WebUchetApkInfo; cleanupPending: boolean }>("/admin/web-uchet-app", token, {
    method: "DELETE",
  });

export const cleanupAdminWebUchetApk = (token: string) =>
  apiRequest<{ cleanupPending: boolean; pendingDeletionCount: number }>(
    "/admin/web-uchet-app/cleanup",
    token,
    { method: "POST" },
  );

export const downloadAdminWebUchetApk = async (token: string): Promise<Blob> => {
  const response = await localizedFetch(`${apiBase || "/api"}/admin/web-uchet-app/download`, {
    headers: { Authorization: `Bearer ${token}` },
  });
  if (!response.ok) {
    throw new Error(`Не удалось скачать APK приложения «Жизнь самурая» (${response.status}).`);
  }
  return response.blob();
};

export const getAdminWebUchetBackups = (token: string, signal?: AbortSignal) =>
  apiRequest<{ backups: WebUchetBackupsInfo }>("/admin/web-uchet-backups", token, { signal });

export const uploadAdminWebUchetBackup = (token: string, file: File) =>
  apiRequest<{
    backups: WebUchetBackupsInfo;
    cleanupPending: boolean;
  }>("/admin/web-uchet-backups", token, {
    method: "POST",
    headers: { "Content-Type": "application/vnd.webuchet.backup" },
    body: file,
  });

export const deleteAdminWebUchetBackup = (token: string, backupId: string) =>
  apiRequest<{
    backups: WebUchetBackupsInfo;
    cleanupPending: boolean;
  }>(`/admin/web-uchet-backups/${encodeURIComponent(backupId)}`, token, {
    method: "DELETE",
  });

export const cleanupAdminWebUchetBackups = (token: string) =>
  apiRequest<{
    backups: WebUchetBackupsInfo;
    cleanupPending: boolean;
  }>("/admin/web-uchet-backups/cleanup", token, { method: "POST" });

export const getAdminSamuraiWorkspace = (token: string, signal?: AbortSignal) =>
  apiRequest<SamuraiWorkspaceSnapshot>("/admin/samurai-workspace", token, { signal });

export const getAdminSamuraiReminders = (token: string, signal?: AbortSignal) =>
  apiRequest<{ reminders: SamuraiWorkspaceReminder[] }>(
    "/admin/samurai-workspace/reminders",
    token,
    { signal },
  );

export const createAdminSamuraiReminder = (
  token: string,
  input: {
    title: string;
    dueAt: string;
    repeatRule: SamuraiWorkspaceReminderRepeatRule;
  },
) =>
  apiRequest<{ reminder: SamuraiWorkspaceReminder }>("/admin/samurai-workspace/reminders", token, {
    method: "POST",
    body: JSON.stringify(input),
  });

export const updateAdminSamuraiReminder = (
  token: string,
  reminderId: string,
  input: { action: "snooze" } | { action: "done"; nextDueAt: string | null },
) =>
  apiRequest<{ reminder: SamuraiWorkspaceReminder | null; deleted: boolean }>(
    `/admin/samurai-workspace/reminders/${encodeURIComponent(reminderId)}`,
    token,
    { method: "PATCH", body: JSON.stringify(input) },
  );

export const deleteAdminSamuraiReminder = (token: string, reminderId: string) =>
  apiRequest<{ deleted: true }>(
    `/admin/samurai-workspace/reminders/${encodeURIComponent(reminderId)}`,
    token,
    { method: "DELETE" },
  );

export const createAdminSamuraiClient = (
  token: string,
  input: Pick<SamuraiWorkspaceClient, "name" | "phone" | "website" | "address">,
) =>
  apiRequest<{ client: SamuraiWorkspaceClient }>("/admin/samurai-workspace/clients", token, {
    method: "POST",
    body: JSON.stringify(input),
  });

export const updateAdminSamuraiClient = (
  token: string,
  clientId: string,
  input: Pick<SamuraiWorkspaceClient, "name" | "phone" | "website" | "address"> & {
    expectedRevision: number;
  },
) =>
  apiRequest<{ client: SamuraiWorkspaceClient }>(
    `/admin/samurai-workspace/clients/${encodeURIComponent(clientId)}`,
    token,
    { method: "PATCH", body: JSON.stringify(input) },
  );

export const updateAdminSamuraiClientDetails = (
  token: string,
  clientId: string,
  input: { expectedDetailsRevision: number; details: SamuraiWorkspaceClientDetails },
) =>
  apiRequest<{ client: SamuraiWorkspaceClient }>(
    `/admin/samurai-workspace/clients/${encodeURIComponent(clientId)}/details`,
    token,
    { method: "PATCH", body: JSON.stringify(input) },
  );

export const createAdminSamuraiProject = (
  token: string,
  input: {
    clientId: string;
    title: string;
    totalKopecks: string;
    deadlineAt?: string | null;
    nextAction?: string;
    nextActionAt?: string | null;
    notes?: string;
    plannedMinutes?: number;
    initialTasks?: string[];
  },
) =>
  apiRequest<{ project: SamuraiWorkspaceProject }>("/admin/samurai-workspace/projects", token, {
    method: "POST",
    body: JSON.stringify(input),
  });

export const updateAdminSamuraiProject = (
  token: string,
  projectId: string,
  input: {
    expectedRevision: number;
    title: string;
    totalKopecks: string;
    status: SamuraiWorkspaceProject["status"];
    deadlineAt: string | null;
    nextAction: string;
    nextActionAt: string | null;
    notes: string;
    plannedMinutes: number;
    estimateStage: SamuraiWorkspaceProject["estimateStage"];
  },
) =>
  apiRequest<{ project: SamuraiWorkspaceProject }>(
    `/admin/samurai-workspace/projects/${encodeURIComponent(projectId)}`,
    token,
    { method: "PATCH", body: JSON.stringify(input) },
  );

export const updateAdminSamuraiProjectDetails = (
  token: string,
  projectId: string,
  input: { expectedDetailsRevision: number; details: SamuraiWorkspaceProjectDetails },
) =>
  apiRequest<{ project: SamuraiWorkspaceProject }>(
    `/admin/samurai-workspace/projects/${encodeURIComponent(projectId)}/details`,
    token,
    { method: "PATCH", body: JSON.stringify(input) },
  );

export const updateAdminSamuraiProjectPlan = (
  token: string,
  projectId: string,
  input: {
    expectedRevision: number;
    nextAction: string;
    nextActionAt: string | null;
  },
) =>
  apiRequest<{ project: SamuraiWorkspaceProject }>(
    `/admin/samurai-workspace/projects/${encodeURIComponent(projectId)}/plan`,
    token,
    { method: "PATCH", body: JSON.stringify(input) },
  );

export const createAdminSamuraiPairingCode = (token: string) =>
  apiRequest<{ code: string; expiresAt: string }>("/admin/samurai-sync/pairing-code", token, {
    method: "POST",
    body: JSON.stringify({}),
  });

export const getAdminSamuraiSyncDevices = (token: string, signal?: AbortSignal) =>
  apiRequest<{ devices: SamuraiSyncDevice[] }>("/admin/samurai-sync/devices", token, { signal });

export const revokeAdminSamuraiSyncDevice = (token: string, deviceId: string) =>
  apiRequest<{ revoked: boolean }>(
    `/admin/samurai-sync/devices/${encodeURIComponent(deviceId)}`,
    token,
    { method: "DELETE" },
  );

export const downloadAdminWebUchetBackup = async (
  token: string,
  backupId: string,
): Promise<Blob> => {
  const response = await localizedFetch(
    `${apiBase || "/api"}/admin/web-uchet-backups/${encodeURIComponent(backupId)}/download`,
    { headers: { Authorization: `Bearer ${token}` } },
  );
  if (!response.ok) {
    throw new Error(`Не удалось скачать резервную копию «Жизни самурая» (${response.status}).`);
  }
  return response.blob();
};

export const getAdminProductAnalytics = (token: string, days: number, signal?: AbortSignal) =>
  apiRequest<AdminProductAnalytics>(`/admin/analytics?days=${days}`, token, { signal });

export const moderateReview = (token: string, reviewId: string, isPublished: boolean) =>
  apiRequest<{ review: Review }>(`/reviews/${reviewId}`, token, {
    method: "PATCH",
    body: JSON.stringify({ isPublished }),
  });
